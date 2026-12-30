package dev.axonia.shared.configuration;

import java.time.Clock;

import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderInitializationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

import dev.axonia.shared.adapter.in.security.BearerRefusals;
import dev.axonia.shared.adapter.in.security.IssuerUnavailableException;
import dev.axonia.shared.adapter.in.security.OwnSignInJwtConverter;
import dev.axonia.shared.api.security.AnonymousPost;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless OAuth2 resource server: every request to the API surface carries a Bearer token issued by the identity
 * provider. CSRF stays disabled (no cookies, no session). The only anonymous API calls are the ones a module
 * contributes as an {@link AnonymousPost}.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final String apiPrefix;

    public SecurityConfig(@Value("${spring.application.name}") String applicationName) {

        this.apiPrefix = "/" + applicationName;
    }

    @Bean
    @Order(3)
    SecurityFilterChain filterChain(HttpSecurity http, AuthenticationEntryPoint problemDetailEntryPoint,
            AuthenticationManagerResolver<HttpServletRequest> bearerAuthenticationManagerResolver,
            ObjectProvider<AnonymousPost> anonymousPosts) throws Exception {

        var anonymous = anonymousPosts.orderedStream().map(post -> apiPrefix + post.path()).toArray(String[]::new);
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    if (anonymous.length > 0) {
                        auth.requestMatchers(HttpMethod.POST, anonymous).permitAll();
                    }
                    auth.requestMatchers(apiPrefix + "/**").authenticated().anyRequest().permitAll();
                })
                .oauth2ResourceServer(
                        oauth2 -> oauth2.authenticationManagerResolver(bearerAuthenticationManagerResolver)
                                .authenticationEntryPoint(problemDetailEntryPoint))
                .build();
    }

    /**
     * The JWT manager's converter is an extension point - the Self-hosted edition supplies one to shape claims its own
     * modules need, and this configuration stays oblivious to what it does, apart from refusing a token that acts for
     * somebody before any converter sees it. Staying inside Spring Security's own bearer-token plumbing - rather than
     * adding a servlet filter - is what keeps every failure mode answering through {@link #problemDetailEntryPoint}.
     *
     * <p>
     * A resolver rather than an {@link AuthenticationManager} bean, which every other chain would pick up too.
     */
    @Bean
    AuthenticationManagerResolver<HttpServletRequest> bearerAuthenticationManagerResolver(JwtDecoder jwtDecoder,
            ObjectProvider<Converter<Jwt, ? extends AbstractAuthenticationToken>> jwtConverter,
            ObjectProvider<Clock> clock) {

        var jwtManager = jwtManager(jwtDecoder, jwtConverter.getIfAvailable(),
                new BearerRefusals(clock.getIfAvailable(Clock::systemUTC)));
        return request -> jwtManager;
    }

    static AuthenticationManager jwtManager(JwtDecoder jwtDecoder,
            @Nullable Converter<Jwt, ? extends AbstractAuthenticationToken> jwtConverter, BearerRefusals refusals) {

        var jwtProvider = new JwtAuthenticationProvider(jwtDecoder);
        jwtProvider.setJwtAuthenticationConverter(new OwnSignInJwtConverter(jwtConverter));
        return answeringForAnUnreachableIssuer(new ProviderManager(jwtProvider), refusals);
    }

    /**
     * An issuer that cannot be reached says nothing about the token, whether the decoder could not be built (its
     * discovery document or keys could not be fetched) or a built decoder could not refresh the keys: the request is
     * answered as the issuer being unavailable, through {@link #problemDetailEntryPoint}, rather than escaping the
     * filter chain as a 500. A refused token is said in the log by {@link BearerRefusals} and answered as before; any
     * other failure is left as it is.
     */
    private static AuthenticationManager answeringForAnUnreachableIssuer(AuthenticationManager jwtManager,
            BearerRefusals refusals) {

        return authentication -> {
            try {
                return jwtManager.authenticate(authentication);
            } catch (JwtDecoderInitializationException e) {
                throw new IssuerUnavailableException(e);
            } catch (AuthenticationServiceException e) {
                if (IssuerUnavailableException.isKeyFetchFailure(e)) {
                    throw new IssuerUnavailableException(e);
                }
                throw e;
            } catch (AuthenticationException e) {
                refusals.refused(authentication, e);
                throw e;
            }
        };
    }

    /**
     * Missing/expired/invalid token → 401 as an RFC 7807 ProblemDetail, matching the app's error style. The detail
     * stays deliberately uninformative beside the machine-readable {@code code}. An issuer that cannot be reached → 503
     * with the code {@code issuer_unavailable}: the token may be fine, so the client must not take it for a signed-out
     * session.
     */
    @Bean
    AuthenticationEntryPoint problemDetailEntryPoint(JsonMapper jsonMapper) {

        return (request, response, exception) -> {
            var problem = problemFor(exception);
            if (exception instanceof IssuerUnavailableException) {
                response.setHeader(HttpHeaders.RETRY_AFTER, IssuerUnavailableException.RETRY_AFTER_SECONDS);
            }
            response.setStatus(problem.getStatus());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(jsonMapper.writeValueAsString(problem));
        };
    }

    private static ProblemDetail problemFor(AuthenticationException exception) {

        if (exception instanceof IssuerUnavailableException) {
            var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "The identity provider cannot be reached");
            problem.setProperty("code", IssuerUnavailableException.CODE);
            return problem;
        }
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication required");
        if (exception instanceof OAuth2AuthenticationException oauth2) {
            problem.setProperty("code", oauth2.getError().getErrorCode());
        }
        return problem;
    }
}

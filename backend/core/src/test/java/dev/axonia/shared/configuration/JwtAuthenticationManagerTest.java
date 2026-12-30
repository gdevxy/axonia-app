package dev.axonia.shared.configuration;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderInitializationException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.nimbusds.jose.RemoteKeySourceException;

import dev.axonia.shared.adapter.in.security.BearerRefusals;
import dev.axonia.shared.adapter.in.security.IssuerUnavailableException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class JwtAuthenticationManagerTest {

    private final JwtDecoder decoder = mock(JwtDecoder.class);

    private final BearerRefusals refusals = new BearerRefusals(Clock.systemUTC());

    @Test
    void aRegisteredConverterShapesTheJwtAuthentication() {

        // given
        var jwt = Jwt.withTokenValue("idp-token").header("alg", "none").subject("alice").build();
        when(decoder.decode("idp-token")).thenReturn(jwt);
        Converter<Jwt, AbstractAuthenticationToken> converter = token -> new TestingAuthenticationToken(
                "converted-" + token.getSubject(), null);
        var manager = SecurityConfig.jwtManager(decoder, converter, refusals);

        // when
        var actual = manager.authenticate(new BearerTokenAuthenticationToken("idp-token"));

        // then - the authentication came from the registered converter, not the default one
        assertThat(actual.getName()).isEqualTo("converted-alice");
    }

    @Test
    void withoutARegisteredConverterTheJwtIsConvertedAsTheResourceServerWould() {

        // given
        var jwt = Jwt.withTokenValue("idp-token").header("alg", "none").subject("alice").claim("scope", "openid email")
                .build();
        when(decoder.decode("idp-token")).thenReturn(jwt);
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when
        var actual = manager.authenticate(new BearerTokenAuthenticationToken("idp-token"));

        // then
        assertThat(actual).isInstanceOf(JwtAuthenticationToken.class);
        assertThat(((JwtAuthenticationToken) actual).getToken()).isSameAs(jwt);
        assertThat(actual.getName()).isEqualTo("alice");
        assertThat(actual.getAuthorities()).extracting(Object::toString).contains("SCOPE_openid", "SCOPE_email");
    }

    @Test
    void aJwtThatActsForSomebodyIsRefusedBeforeTheRegisteredConverterSeesIt(CapturedOutput output) {

        // given
        when(decoder.decode("idp-token")).thenReturn(actingToken());
        var converted = new AtomicBoolean();
        Converter<Jwt, AbstractAuthenticationToken> converter = token -> {
            converted.set(true);
            return new TestingAuthenticationToken(token.getSubject(), null);
        };
        var manager = SecurityConfig.jwtManager(decoder, converter, refusals);

        // when
        var actual = catchThrowable(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")));

        // then
        assertThat(actual).isInstanceOf(InvalidBearerTokenException.class)
                .hasMessage("Only a person's own sign-in is accepted, and this token acts for somebody.");
        assertThat(converted).isFalse();
        assertThat(output.getOut()).contains(
                "Refused a bearer token: Only a person's own sign-in is accepted, and this token acts for somebody.");
    }

    @Test
    void aJwtThatActsForSomebodyIsRefusedWithoutARegisteredConverter() {

        // given
        when(decoder.decode("idp-token")).thenReturn(actingToken());
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when / then
        assertThatThrownBy(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void aRefusedJwtIsSaidInTheLogAndRefusedAsBefore(CapturedOutput output) {

        // given
        var refusal = new BadJwtException("Signed JWT rejected: Invalid signature");
        when(decoder.decode("idp-token")).thenThrow(refusal);
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when
        var actual = catchThrowable(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")));

        // then
        assertThat(actual).isInstanceOf(InvalidBearerTokenException.class).hasCause(refusal);
        assertThat(output.getOut()).contains(
                "Refused a bearer token: Signed JWT rejected: Invalid signature (iss=unreadable, aud=unreadable)");
    }

    @Test
    void anIssuerThatCannotBeReachedIsTheIssuerBeingUnavailable(CapturedOutput output) {

        // given
        var unreachable = new JwtDecoderInitializationException("discovery failed", new IllegalStateException());
        when(decoder.decode("idp-token")).thenThrow(unreachable);
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when / then - an AuthenticationException the entry point answers, not a raw exception escaping as a 500
        assertThatThrownBy(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")))
                .isInstanceOf(IssuerUnavailableException.class).hasCause(unreachable);
        assertThat(output.getOut()).doesNotContain("Refused a bearer token");
    }

    @Test
    void keysThatCannotBeFetchedAreTheIssuerBeingUnavailable() {

        // given - a built decoder that must refresh the issuer's keys, which cannot be reached
        when(decoder.decode("idp-token")).thenThrow(new JwtException("Read timed out",
                new RemoteKeySourceException("Read timed out", new SocketTimeoutException("Read timed out"))));
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when / then
        assertThatThrownBy(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")))
                .isInstanceOf(IssuerUnavailableException.class).rootCause().isInstanceOf(SocketTimeoutException.class);
    }

    @Test
    void aDecoderFailureThatIsNotTheIssuerIsLeftAsItIs(CapturedOutput output) {

        // given
        when(decoder.decode("idp-token")).thenThrow(new JwtException("An unexpected processing failure"));
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when / then
        assertThatThrownBy(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token")))
                .isInstanceOf(AuthenticationServiceException.class).hasMessage("An unexpected processing failure");
        assertThat(output.getOut()).doesNotContain("Refused a bearer token");
    }

    @Test
    void anUnexpectedFailureIsNotTheIssuerBeingUnavailable() {

        // given - a bug on the JWT path must stay a 500 with its stack trace
        var bug = new IllegalStateException("bug");
        when(decoder.decode("idp-token")).thenThrow(bug);
        var manager = SecurityConfig.jwtManager(decoder, null, refusals);

        // when / then
        assertThatThrownBy(() -> manager.authenticate(new BearerTokenAuthenticationToken("idp-token"))).isSameAs(bug);
    }

    private static Jwt actingToken() {

        return Jwt.withTokenValue("idp-token").header("alg", "none").subject("alice")
                .claim("act", Map.of("sub", "service-1")).build();
    }
}

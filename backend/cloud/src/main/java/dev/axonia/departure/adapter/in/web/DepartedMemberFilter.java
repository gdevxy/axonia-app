package dev.axonia.departure.adapter.in.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import dev.axonia.departure.api.Departures;
import dev.axonia.shared.api.tenancy.OrganizationResolver;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/**
 * Refuses every request that names an Organization its caller is out of, whatever credential carries it. A token stays
 * valid for minutes after a removal and an agent's for months, so the recorded departure decides and not the token.
 *
 * <p>
 * Only {@code /public/**} is exempt, for the reason {@code OrganizationLifecycleFilter} gives: nobody is refused there
 * what a stranger gets. A caller that is not a person, such as a directory pushing its people, carries no JWT and
 * passes.
 */
@RequiredArgsConstructor
public class DepartedMemberFilter extends OncePerRequestFilter {

    private static final String PUBLIC_PATH_PREFIX = "/public/";

    private final OrganizationResolver resolver;
    private final Departures departures;
    private final JsonMapper jsonMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        return request.getRequestURI().startsWith(PUBLIC_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (isDeparted()) {
            refuse(response);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isDeparted() {

        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller
                && resolver.currentOrganization()
                        .filter(organizationId -> departures.hasEnded(organizationId, caller.getToken().getSubject()))
                        .isPresent();
    }

    private void refuse(HttpServletResponse response) throws IOException {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "This membership has ended.");
        problem.setProperty("code", "membership_ended");
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }
}

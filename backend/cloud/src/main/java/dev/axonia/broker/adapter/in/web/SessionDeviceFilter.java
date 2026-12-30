package dev.axonia.broker.adapter.in.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import dev.axonia.broker.application.SessionDeviceRecorder;
import dev.axonia.broker.configuration.SessionDeviceFilterConfig;
import dev.axonia.identity.api.ClaimsReader;
import lombok.RequiredArgsConstructor;

/**
 * Learns the device behind the caller's own identity-provider session, from the request already in flight.
 *
 * <p>
 * A stateless resource server has no sign-in event to hang this on, so the first authenticated request a session makes
 * is the moment its device becomes knowable - the same reasoning, and the same debounce, as {@code
 * UserProvisioningFilter} beside it. Nothing downstream waits on the result: the recording is a side effect of a
 * request that was going to happen anyway, and its store fails open.
 *
 * <p>
 * Two requests record nothing.
 *
 * <ul>
 * <li>Anything under {@code /public/}, which is reachable anonymously.
 * <li>A token carrying no {@code sid}: a personal access token looks like this, and there is no session to attach a
 * device to.
 * </ul>
 *
 * <p>
 * Registered via {@link SessionDeviceFilterConfig} rather than annotated {@code @Component}, for the reason its sibling
 * documents: a {@code Filter} bean is auto-detected by every {@code @WebMvcTest} controller slice, which would then
 * fail on the absent collaborators.
 */
@RequiredArgsConstructor
public class SessionDeviceFilter extends OncePerRequestFilter {

    private static final String PUBLIC_PATH_PREFIX = "/public/";

    private final SessionDeviceRecorder recorder;
    private final ClaimsReader claimsReader;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith(PUBLIC_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        recordDevice(request);
        filterChain.doFilter(request, response);
    }

    private void recordDevice(HttpServletRequest request) {

        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken) {
            recorder.seen(claimsReader.read().sid(), request.getHeader(HttpHeaders.USER_AGENT));
        }
    }
}

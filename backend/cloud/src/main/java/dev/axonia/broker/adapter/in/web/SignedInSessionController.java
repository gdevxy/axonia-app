package dev.axonia.broker.adapter.in.web;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.broker.application.SignedInSessionService;
import dev.axonia.broker.domain.SignedInSession;
import dev.axonia.broker.domain.SignedInSessionsRateLimitedException;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.shared.api.web.ClientAddress;
import lombok.RequiredArgsConstructor;

/**
 * The signed-in sessions a member can see and end for their own account.
 *
 * <p>
 * Every route here is scoped by the caller's own JWT {@code sub}, read through {@link ClaimsReader} and nowhere else:
 * there is no path variable, query parameter, request body field, or header that names a user, and there must never be
 * one. Keycloak's session-delete calls take no user id at all, so a route that accepted one would let any caller end a
 * stranger's session by guessing or observing its id - {@code IdentitySessions#end} refuses that at the port, but this
 * controller does not even give a caller the chance to try.
 */
@RestController
@RequestMapping("/${spring.application.name}/me/sessions")
@RequiredArgsConstructor
public class SignedInSessionController {

    private final SignedInSessionService signedInSessions;
    private final ClaimsReader claimsReader;
    private final SignedInSessionRevokeRateLimiter revokeRateLimiter;

    @GetMapping
    List<SignedInSession> list() {

        var claims = claimsReader.read();
        return signedInSessions.forMember(claims.userId(), claims.sid());
    }

    /**
     * Ends one of the caller's own sessions. {@code IdentitySessions#end} refuses, with a 404, a session id that does
     * not belong to the caller - this is the outer of the two checks, since the user id it passes down can only ever be
     * the caller's own.
     */
    @DeleteMapping("/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(@PathVariable String sessionId, HttpServletRequest request) {

        requireBudget(request);
        signedInSessions.end(claimsReader.read().userId(), sessionId);
    }

    /**
     * Ends every session the caller has open, including the one this very request is made through. Keycloak's
     * sign-out-everywhere call has no way to exclude the caller's own session, and a member reaching for this after
     * losing a device expects nothing to survive it - so the browser making this call is signed out of the identity
     * provider too. Clearing the edge's own session cookie, so the browser itself notices, is a separate concern this
     * endpoint does not address.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endAll(HttpServletRequest request) {

        requireBudget(request);
        signedInSessions.endAll(claimsReader.read().userId());
    }

    private void requireBudget(HttpServletRequest request) {

        var attempt = revokeRateLimiter.allow(ClientAddress.of(request));
        if (!attempt.allowed()) {
            throw new SignedInSessionsRateLimitedException(attempt);
        }
    }
}

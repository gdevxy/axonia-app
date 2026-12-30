package dev.axonia.broker.domain;

import dev.axonia.shared.api.error.NotFoundException;

/**
 * A caller asked {@code IdentitySessions#end} to end a session id that does not belong to the given user.
 *
 * <p>
 * Keycloak's session-delete call takes only a session id, no user id, so without this check the port would hand any
 * caller a way to end a stranger's session by guessing or observing its id. This is raised identically whether the id
 * belongs to someone else or does not exist at all - the port has no reason to tell those two apart, and a caller that
 * could would learn something about a session it does not own.
 *
 * <p>
 * Extends {@link NotFoundException} rather than something narrower: a session the caller does not own does not exist as
 * far as the caller is concerned, which is exactly the non-disclosure property above. That also gets this mapped to a
 * 404 by the global exception handler for free.
 */
public class SessionNotOwnedException extends NotFoundException {

    private SessionNotOwnedException(String message) {
        super(message);
    }

    public static SessionNotOwnedException of(String sessionId) {
        return new SessionNotOwnedException("Session is not owned by the given user: " + sessionId);
    }
}

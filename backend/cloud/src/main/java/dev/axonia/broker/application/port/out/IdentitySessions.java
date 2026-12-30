package dev.axonia.broker.application.port.out;

import java.util.List;

import dev.axonia.broker.domain.SessionNotOwnedException;
import dev.axonia.broker.domain.SignedInSession;

/**
 * Outbound port for the sessions a member's identity provider account holds - the "Signed-in sessions" a member can see
 * and end for themselves. There is no axonia-owned table behind this: a session lives entirely in the identity
 * provider, and this port is the only way the rest of the application reaches it.
 *
 * <p>
 * Every {@link SignedInSession} an implementation returns carries {@code current = false}; see that record for why.
 *
 * <p>
 * {@link #end} must refuse to end a session that does not belong to {@code userId}, raising
 * {@link SessionNotOwnedException} rather than silently doing nothing - a silent no-op is indistinguishable from
 * success to a caller, and one identity provider call to end a session takes no user id at all to check that against.
 */
public interface IdentitySessions {

    /** All sessions currently open for {@code userId}, oldest first is not guaranteed. */
    List<SignedInSession> list(String userId);

    /**
     * Ends one session belonging to {@code userId}.
     *
     * @throws SessionNotOwnedException
     *             if {@code sessionId} is not a session of {@code userId} - including when it belongs to someone else,
     *             or does not exist at all
     */
    void end(String userId, String sessionId);

    /** Ends every session belonging to {@code userId}, including the one the caller is asking through. */
    void endAll(String userId);
}

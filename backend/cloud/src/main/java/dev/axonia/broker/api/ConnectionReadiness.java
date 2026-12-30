package dev.axonia.broker.api;

import java.util.List;

/**
 * Whether a connection can actually sign somebody in, derived from what axonia checked rather than read off a stored
 * flag.
 *
 * <p>
 * {@code health} answers whether Keycloak is currently provisioned the way this connection's spec says it should be - a
 * configuration comparison that never tries a credential, never resolves a domain, and never contacts the identity
 * provider's own sign-in endpoint. A connection whose provider answers HTTP 502 at its own door can hold
 * {@code HEALTHY} forever. {@link #of} instead reads the three facts that were actually exercised: whether the
 * connection is turned off, whether the last brokered sign-in test passed, and whether any email domain is currently
 * routing sign-in to it.
 */
public enum ConnectionReadiness {

    /** Explicitly turned off. Whatever the last test or the routing table say, nobody may sign in through it. */
    DISABLED,

    /** The last brokered sign-in test failed, or none has ever been run. An untested connection is not reachable. */
    NOT_REACHABLE,

    /** The last test passed and no email domain is currently routing sign-in to this connection. */
    REACHABLE_ROUTING_NOBODY,

    /** The last test passed and at least one email domain is routing sign-in to this connection. */
    LIVE;

    /**
     * Derives readiness from the three facts axonia actually checked.
     *
     * <p>
     * {@code DRAFT} is deliberately not special-cased: it falls through the same fact-based branches as {@code ENABLED}
     * rather than being forced to {@link #NOT_REACHABLE} the way {@link #DISABLED} is forced. A SAML connection saved
     * as a draft with blank metadata leaves its {@code sso_connection_domain} rows, and therefore Keycloak's own
     * provisioning, exactly as they were - so a draft that was tested and is still routing is still live, and reporting
     * otherwise would be inventing an answer nothing checked, which is the exact lie this derivation exists to stop
     * telling. An untested draft still lands on {@link #NOT_REACHABLE} the same way an untested {@code ENABLED}
     * connection does, because nothing here has been exercised either.
     */
    public static ConnectionReadiness of(SsoConnectionStatus status, ConnectionTestOutcome lastTestOutcome,
            List<String> routedDomains) {

        if (status == SsoConnectionStatus.DISABLED) {
            return DISABLED;
        }
        if (lastTestOutcome != ConnectionTestOutcome.PASSED) {
            return NOT_REACHABLE;
        }
        if (routedDomains.isEmpty()) {
            return REACHABLE_ROUTING_NOBODY;
        }
        return LIVE;
    }
}

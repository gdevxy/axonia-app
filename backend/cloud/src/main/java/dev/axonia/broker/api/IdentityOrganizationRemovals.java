package dev.axonia.broker.api;

import java.time.Duration;

/**
 * The identity provider's Organizations that have to go, written down before anything depends on them going. A sweep
 * repeats every removal until it is done, so an identity provider that does not answer only delays it.
 *
 * <p>
 * {@link #schedule} and {@link #withdraw} run under the RLS scope of the Organization and join the caller's
 * transaction.
 */
public interface IdentityOrganizationRemovals {

    /** Due once {@code grace} has passed. */
    void schedule(String organizationId, Duration grace);

    /** Whether it still stood and had not begun, so that the Organization stays for good. */
    boolean withdraw(String organizationId);

    /**
     * Removes the Organization and what belongs to it alone: the providers of its own connections, and the accounts
     * that have no other way in and no other membership. Everybody else keeps their account. Quiet when nothing is
     * scheduled. Must not be called inside a transaction. Throws when the identity provider does not answer, and the
     * removal then stays due.
     */
    void carryOut(String organizationId);
}

package dev.axonia.departure.api;

/**
 * How a membership of an Organization ends and starts again. Every call that changes something runs under the RLS scope
 * of that Organization, and holds its membership lock until the surrounding transaction ends. Who may ask is the
 * caller's to decide.
 */
public interface Departures {

    /**
     * Ends everything the person holds in the Organization and keeps them out until an Owner lets them back in.
     * Repeating it is harmless. Refuses with {@code cannot_remove_self}, {@code managed_by_directory} and
     * {@code last_owner}.
     */
    void remove(Removal removal);

    /**
     * Ends the same, without a block: any way in works again. Quiet when the person is out already. Refuses with
     * {@code managed_by_directory} and {@code last_owner}.
     */
    void leave(String organizationId, String subject);

    /**
     * {@link #remove} for a caller that ends several memberships at once: the identity provider hears nothing until the
     * caller passes them on through {@link IdentityMembership#passOn}.
     */
    void removeUntold(Removal removal);

    /** {@link #leave} under the same condition. */
    void leaveUntold(String organizationId, String subject);

    /**
     * The same for an erasure, which no guard may refuse: it goes through one Organization after another, and stopping
     * halfway would leave it half done.
     */
    void leaveForErasure(String organizationId, String subject);

    /**
     * Makes somebody who is out a member again, the identity provider's membership included. Must not be called inside
     * a transaction, because the identity provider is asked first. Refuses with {@code account_gone} when it no longer
     * holds that account, and with {@code managed_by_directory} while a directory has the person switched off.
     */
    void letBackIn(String organizationId, String subject);

    /**
     * Refuses with {@code removed_from_organization} whoever an Owner removed, and with {@code managed_by_directory}
     * whoever a directory switched off.
     */
    void requireNotRemoved(String organizationId, String subject);

    /**
     * Notes in the joining transaction that somebody belongs here, for the identity provider to be told, and ends the
     * departure of whoever left before. Returns whether they were out.
     */
    boolean returned(String organizationId, String subject);

    /** Whether this person's membership has ended, whoever ended it. False for somebody who never had one. */
    boolean isOut(String organizationId, String subject);
}

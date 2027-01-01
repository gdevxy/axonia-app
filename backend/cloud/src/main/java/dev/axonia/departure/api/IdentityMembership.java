package dev.axonia.departure.api;

/** Keeps the identity provider's record of who belongs to an Organization in step with the one held here. */
public interface IdentityMembership {

    /**
     * Makes somebody who joined here a member at the identity provider too, and nobody who is out again meanwhile. No
     * deletion comes in between. Runs under the RLS scope of the Organization, outside any transaction. False, with
     * nothing done, when the Organization is gone. Refuses as busy when too many others are being added: the membership
     * stands, and {@code IdentityCatchUpSweep} adds whoever does not ask again.
     */
    boolean confirm(String organizationId, String subject);
}

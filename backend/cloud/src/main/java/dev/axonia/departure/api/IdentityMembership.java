package dev.axonia.departure.api;

import java.util.Collection;

/** Keeps the identity provider's record of who belongs to an Organization in step with the one held here. */
public interface IdentityMembership {

    /**
     * Makes somebody who joined here a member at the identity provider too, and nobody who is out again meanwhile. No
     * deletion comes in between. Runs under the RLS scope of the Organization, outside any transaction. False, with
     * nothing done, when the Organization is gone. Refuses as busy when too many others are being added: the membership
     * stands, and {@code IdentityCatchUpSweep} adds whoever does not ask again.
     */
    boolean confirm(String organizationId, String subject);

    /**
     * Ends at the identity provider the memberships that ended here, one after another. Runs under the RLS scope of the
     * Organization, outside any transaction. Never refuses: it passes on a first few and stops at one that fails or
     * finds no place, and {@code IdentityCatchUpSweep} passes on the others.
     */
    void passOn(String organizationId, Collection<String> subjects);
}

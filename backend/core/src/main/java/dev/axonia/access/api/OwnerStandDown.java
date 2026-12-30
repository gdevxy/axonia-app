package dev.axonia.access.api;

import java.util.Optional;

/** Lets an Owner go before their account is erased, while every Organization can still refuse. */
public interface OwnerStandDown {

    /**
     * Takes the Owner role from {@code subject} and answers what {@link #reinstate} gives back; empty when they do not
     * hold it directly. Refuses with {@code last_owner} when {@link OrganizationOwners#isSoleOwner} holds, decided
     * under the membership lock.
     */
    Optional<FormerOwner> standDown(String organizationId, String subject);

    /** Gives the Owner role back to somebody who stood down for nothing. */
    void reinstate(FormerOwner owner);
}

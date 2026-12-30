package dev.axonia.access.api;

/** Who owns an Organization, as the modules acting on its behalf need to know it. */
public interface OrganizationOwners {

    /**
     * Whether {@code subject} is the sole Owner of this Organization. Ungated: the caller acts across an arbitrary
     * Organization with no HTTP request and no permission of its own.
     */
    boolean isSoleOwner(String organizationId, String subject);

    /**
     * Whether {@code subject} is the only person bound directly to the Owner role, so that the Organization would be
     * left without an Owner if they went. Never true where ownership is anchored outside the product.
     */
    boolean isLastOwner(String organizationId, String subject);

    /**
     * Refuses with {@code last_owner} when {@link #isLastOwner} holds. Holds the Organization's membership lock until
     * the caller's transaction ends, so two Owners going at once cannot both pass.
     */
    void requireAnotherOwner(String organizationId, String subject);

    /** Whether the caller holds this Organization's seeded Owner role through any binding the gate matches. */
    boolean callerHoldsOwnerRole(String organizationId);
}

package dev.axonia.community.api;

/**
 * Provisions an Organization's first community and enrolls its joiners, inside the caller's transaction and RLS scope.
 */
public interface CommunityProvisioning {

    /**
     * Holds every community of the Organization until the caller's transaction ends: an edit under way is waited for
     * and none begins, while joining goes on. Whoever deletes them calls it before any other lock, because an edit
     * holds its community first and may need the Organization after it.
     */
    void hold(String organizationId);

    Community provisionInitial(ProvisionCommunityRequest request);

    /** {@code true} when a new membership was inserted, {@code false} when one already existed. */
    boolean enrollJoiner(String organizationId, String userId);

    /** The same for one community of several, and only while it is active. {@code false} when it is not there. */
    boolean enroll(String organizationId, String slug, String userId);
}

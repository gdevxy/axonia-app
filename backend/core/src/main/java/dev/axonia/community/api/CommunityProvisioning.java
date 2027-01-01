package dev.axonia.community.api;

/**
 * Provisions an Organization's first community and enrolls its joiners, inside the caller's transaction and RLS scope.
 */
public interface CommunityProvisioning {

    Community provisionInitial(ProvisionCommunityRequest request);

    /** {@code true} when a new membership was inserted, {@code false} when one already existed. */
    boolean enrollJoiner(String organizationId, String userId);

    /** The same for one community of several, and only while it is active. {@code false} when it is not there. */
    boolean enroll(String organizationId, String slug, String userId);
}

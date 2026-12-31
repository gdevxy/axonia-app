package dev.axonia.privacy.application;

/**
 * One reason {@link AccountErasure#erase(String)} cannot proceed yet, as data rather than a formatted message, so a
 * caller such as the erasure-preflight endpoint can render every blocker - and name the Organization, or the community
 * that needs to go first - without parsing prose out of an exception message. Only {@code SOLE_OWNER} names a
 * community, and only where the Organization is that one community.
 */
public record ErasureBlocker(BlockerKind kind, String organizationId, String organizationName, String communityName) {

    /**
     * {@code ENTERPRISE_MEMBERSHIP}: the person belongs to an Organization that exercises their data rights itself, so
     * their data there is not theirs to erase until that membership ends.
     * <p>
     * {@code SOLE_OWNER}: the person is the last one bound directly to the Owner role of an Organization, which would
     * be left without an Owner.
     */
    public enum BlockerKind {
        ENTERPRISE_MEMBERSHIP, SOLE_OWNER
    }
}

package dev.axonia.hub.domain;

import java.time.Instant;

import lombok.Builder;

/**
 * One shareable invite link into a self-serve hub. Nullable expiresAt/maxUses mean "never" / "no limit"; revocation is
 * soft (revokedAt) so use history survives for attribution.
 */
@Builder(toBuilder = true)
public record CommunityInvite(Long id, String organizationId, String code, String createdBy, Instant expiresAt,
        Integer maxUses, int useCount, Instant revokedAt, Instant createdAt, Instant updatedAt, Long version) {

    /** Lets somebody new in. */
    public boolean isUsable(Instant now) {

        return isOpen(now) && !isUsedUp();
    }

    /** Neither revoked nor expired. Used up or not, it still answers a member. */
    public boolean isOpen(Instant now) {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }

    public boolean isUsedUp() {
        return maxUses != null && useCount >= maxUses;
    }
}

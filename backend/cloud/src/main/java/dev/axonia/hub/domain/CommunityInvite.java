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

    /** The one validity predicate, applied identically on preview and accept. */
    public boolean isUsable(Instant now) {

        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now))
                && (maxUses == null || useCount < maxUses);
    }
}

package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * One shareable invite link into a self-serve hub. Nullable expiresAt/maxUses mean "never" / "no limit"; revocation is
 * soft (revokedAt) so use history survives for attribution.
 */
@Getter
@Builder(toBuilder = true)
@ToString
@Table("community_invite")
public class CommunityInviteEntity implements Entity {

    @Id
    private Long id;

    private String organizationId;
    private String code;
    private String createdBy;
    private Instant expiresAt;
    private Integer maxUses;
    private int useCount;
    private Instant revokedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}

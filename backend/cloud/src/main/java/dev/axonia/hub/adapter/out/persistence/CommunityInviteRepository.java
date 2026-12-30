package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

public interface CommunityInviteRepository extends CrudRepository<CommunityInviteEntity, Long> {

    Optional<CommunityInviteEntity> findByCode(String code);

    Optional<CommunityInviteEntity> findByOrganizationIdAndId(String organizationId, Long id);

    List<CommunityInviteEntity> findByOrganizationIdOrderByCreatedAtDesc(String organizationId);

    List<CommunityInviteEntity> findByOrganizationIdAndCreatedByOrderByCreatedAtDesc(String organizationId,
            String createdBy);

    /**
     * Atomically consumes one use. Re-checks the whole validity predicate inside the UPDATE so a racing last-use accept
     * resolves in the database: exactly one caller sees 1 row updated.
     */
    @Modifying
    @Query("""
            UPDATE community_invite SET use_count = use_count + 1
            WHERE id = :id AND revoked_at IS NULL
              AND (expires_at IS NULL OR expires_at > now())
              AND (max_uses IS NULL OR use_count < max_uses)
            """)
    int consumeUse(@Param("id") Long id);

    /** Bumps {@code version}, so that nobody holding a row read before writes it back as valid. */
    @Modifying
    @Query("""
            UPDATE community_invite SET revoked_at = :at, updated_at = :at, version = version + 1
            WHERE organization_id = :organizationId AND revoked_at IS NULL
            """)
    void revokeAll(@Param("organizationId") String organizationId, @Param("at") Instant at);

    @Modifying
    @Query("DELETE FROM community_invite WHERE organization_id = :organizationId")
    void deleteByOrganizationId(@Param("organizationId") String organizationId);
}

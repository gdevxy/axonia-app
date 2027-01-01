package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

interface HubCardRepository extends CrudRepository<HubCardEntity, String> {

    boolean existsByPublicAddress(String publicAddress);

    /** Raw {@code @Query} update bypasses auditing, so {@code updated_at} comes from the caller's own Clock. */
    @Modifying
    @Query("UPDATE hub_card SET member_count = member_count + 1, updated_at = :updatedAt WHERE organization_id = :id")
    void incrementMemberCount(@Param("id") String id, @Param("updatedAt") Instant updatedAt);

    /** Same by-hand {@code updated_at} stamp as {@link #incrementMemberCount}. */
    @Modifying
    @Query("UPDATE hub_card SET badge_key = :badgeKey, accent_color = :accentColor, updated_at = :updatedAt "
            + "WHERE organization_id = :id")
    void updateLook(@Param("id") String id, @Param("badgeKey") String badgeKey,
            @Param("accentColor") String accentColor, @Param("updatedAt") Instant updatedAt);

    /** Floored at zero; same by-hand {@code updated_at} stamp as {@link #incrementMemberCount}. */
    @Modifying
    @Query("UPDATE hub_card SET member_count = GREATEST(member_count - 1, 0), updated_at = :updatedAt "
            + "WHERE organization_id = :id")
    void decrementMemberCount(@Param("id") String id, @Param("updatedAt") Instant updatedAt);
}

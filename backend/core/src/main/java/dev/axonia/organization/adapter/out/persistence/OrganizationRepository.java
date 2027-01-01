package dev.axonia.organization.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.domain.KindChange;

public interface OrganizationRepository extends CrudRepository<OrganizationEntity, String> {

    @Query("SELECT * FROM organization WHERE id = :id FOR NO KEY UPDATE")
    Optional<OrganizationEntity> lock(@Param("id") String id);

    @Query("SELECT * FROM organization WHERE id = :id FOR KEY SHARE")
    Optional<OrganizationEntity> keep(@Param("id") String id);

    /** Stamps {@code updated_at} itself, as {@link #updateCommunicationsEnabled} does. */
    @Modifying
    @Query("UPDATE organization SET name = :name, updated_at = :updatedAt WHERE id = :id")
    int rename(@Param("id") String id, @Param("name") String name, @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("UPDATE organization SET name = :name, updated_at = :updatedAt WHERE id = :id AND kind = :kind")
    int renameWhile(@Param("kind") OrganizationKind kind, @Param("id") String id, @Param("name") String name,
            @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("""
            UPDATE organization
            SET kind = :#{#change.to().name()}, name = :#{#change.name()}, updated_at = :updatedAt
            WHERE id = :id AND kind = :#{#change.from().name()}
            """)
    int convert(@Param("id") String id, @Param("change") KindChange change, @Param("updatedAt") Instant updatedAt);

    /**
     * Toggles the organization-wide kill switch for outbound member messaging. Stamps {@code updated_at} itself (from
     * the caller's injected {@link java.time.Clock}, never SQL {@code now()}) because this bypasses the
     * {@code @LastModifiedDate} auditing that a {@code save} would otherwise apply. Returns the affected row count so
     * the caller can fail loudly on a stale id rather than silently no-op.
     */
    @Modifying
    @Query("UPDATE organization SET communications_enabled = :enabled, updated_at = :updatedAt WHERE id = :id")
    int updateCommunicationsEnabled(@Param("id") String id, @Param("enabled") boolean enabled,
            @Param("updatedAt") Instant updatedAt);
}

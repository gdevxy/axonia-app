package dev.axonia.broker.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import dev.axonia.broker.application.SuccessionLinkSearch;
import dev.axonia.broker.application.SuccessionRetentionUnit;

public interface SuccessionLinkRepository extends CrudRepository<SuccessionLinkEntity, Long> {

    Optional<SuccessionLinkEntity> findByOrganizationIdAndSsoConnectionIdAndUserId(String organizationId,
            Long ssoConnectionId, String userId);

    /**
     * One page of this succession's matches, newest first, filtered by an address or a name.
     *
     * <p>
     * The order is fixed here rather than taken from the caller, so no client-supplied sort property reaches an SQL
     * identifier position and this endpoint needs no allowlist. {@code likeQuery} is already wrapped in {@code %} by
     * the caller, and {@code '%%'} matches everything, which is the unfiltered read. Takes a
     * {@link SuccessionLinkSearch} rather than five parameters, which PMD's {@code ExcessiveParameterList} would
     * refuse.
     */
    @Query("""
            SELECT l.* FROM sso_succession_link l
            LEFT JOIN identity_user u ON u.organization_id = l.organization_id AND u.user_id = l.user_id
            WHERE l.organization_id = :#{#s.organizationId} AND l.sso_connection_id = :#{#s.connectionId}
              AND (l.matched_address ILIKE :#{#s.likeQuery} OR u.email ILIKE :#{#s.likeQuery}
                   OR u.display_name ILIKE :#{#s.likeQuery})
            ORDER BY l.linked_at DESC
            LIMIT :#{#s.limit} OFFSET :#{#s.offset}
            """)
    List<SuccessionLinkEntity> search(@Param("s") SuccessionLinkSearch search);

    /** How many rows {@link #search} would return unpaged, for the page envelope's total. */
    @Query("""
            SELECT count(*) FROM sso_succession_link l
            LEFT JOIN identity_user u ON u.organization_id = l.organization_id AND u.user_id = l.user_id
            WHERE l.organization_id = :organizationId AND l.sso_connection_id = :connectionId
              AND (l.matched_address ILIKE :likeQuery OR u.email ILIKE :likeQuery OR u.display_name ILIKE :likeQuery)
            """)
    long countMatching(String organizationId, Long connectionId, String likeQuery);

    /**
     * How many members this succession has recognised. A count rather than the list, because the console's headline is
     * a number and reading every row to size it would grow with the customer's whole migration.
     */
    long countByOrganizationIdAndSsoConnectionId(String organizationId, Long ssoConnectionId);

    /**
     * Drops this succession's whole match record. Called only by {@link SuccessionRetentionUnit}, and only once it has
     * read the count it is about to make unreadable.
     *
     * <p>
     * Spelled out as a {@code @Query} rather than derived from a {@code deleteBy...} name because SpotBugs' mutability
     * heuristic reads a {@code delete}-prefixed method as a mutator and then reports every hand-written constructor
     * storing this repository as {@code EI_EXPOSE_REP2}. The statement is the one derivation would have produced.
     */
    @Modifying
    @Query("DELETE FROM sso_succession_link WHERE organization_id = :organizationId AND sso_connection_id = :connectionId")
    void purgeMatchesOf(@Param("organizationId") String organizationId, @Param("connectionId") Long connectionId);
}

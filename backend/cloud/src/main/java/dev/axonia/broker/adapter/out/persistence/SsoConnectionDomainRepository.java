package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import dev.axonia.broker.application.ConnectionTestUpdate;
import dev.axonia.broker.application.RouteTestUpdate;

public interface SsoConnectionDomainRepository extends CrudRepository<SsoConnectionDomainEntity, Long> {

    List<SsoConnectionDomainEntity> findBySsoConnectionId(Long id);

    List<SsoConnectionDomainEntity> findByOrganizationId(String organizationId);

    Optional<SsoConnectionDomainEntity> findByOrganizationIdAndKeycloakIdpAlias(String organizationId, String alias);

    void deleteBySsoConnectionId(Long id);

    /**
     * Records what the last brokered sign-in test through one derived alias said, on that alias's own route row.
     *
     * <p>
     * A targeted UPDATE rather than an entity save, for the reason {@link SsoConnectionRepository#stampTestResult} is
     * one: the verdict arrives on its own request, from a browser holding no axonia session, and an administrator
     * saving the connection in another tab must not turn it into an optimistic-locking failure on a write whose ticket
     * is already spent. It leaves {@code version} and {@code updated_at} alone: a test verdict is not an edit.
     *
     * <p>
     * The row is addressed by Organization and alias, never by connection id alone: a derived alias is a pure function
     * of its domain and belongs to exactly one row within an Organization, and a bare alias is realm-global with no
     * unique index (V86), so the Organization is what keeps a legacy duplicate in another Organization untouched.
     *
     * <p>
     * The four values travel as a {@link RouteTestUpdate} to stay under PMD's {@code ExcessiveParameterList} threshold
     * of 5. {@code testedAt} stays outside that record as a plain named parameter: Spring Data JDBC's SpEL binding
     * bypasses the {@code Instant} -> timestamp converter, so {@code :#{#v.testedAt}} would reach the driver as an
     * unparseable ISO string - the same reason {@link SsoConnectionRepository#stampTestResult} keeps its own timestamp
     * out of {@link ConnectionTestUpdate}. The two enums convert through SpEL and are stored as their own names. Never
     * SQL {@code now()}: the application drives time.
     */
    @Modifying
    @Query("""
            UPDATE sso_connection_domain
            SET last_test_outcome = :#{#v.outcome}, last_test_detail = :#{#v.detail}, last_test_at = :testedAt
            WHERE organization_id = :#{#v.organizationId} AND keycloak_idp_alias = :#{#v.keycloakIdpAlias}
            """)
    void stampRouteTestResult(@Param("v") RouteTestUpdate v, @Param("testedAt") Instant testedAt);
}

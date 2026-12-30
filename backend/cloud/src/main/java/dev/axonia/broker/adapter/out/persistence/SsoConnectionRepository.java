package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import dev.axonia.broker.adapter.out.http.SamlMetadataSource;
import dev.axonia.broker.application.ConnectionTestUpdate;
import dev.axonia.broker.application.MetadataCheckUpdate;
import dev.axonia.broker.application.SsoWatchUnit;

public interface SsoConnectionRepository extends CrudRepository<SsoConnectionEntity, Long> {

    List<SsoConnectionEntity> findByOrganizationId(String organizationId);

    Optional<SsoConnectionEntity> findByOrganizationIdAndId(String organizationId, Long id);

    Optional<SsoConnectionEntity> findByOrganizationIdAndKeycloakIdpAlias(String organizationId,
            String keycloakIdpAlias);

    /**
     * The Organization's connections declaring that they succeed this one - in practice never more than one.
     *
     * <p>
     * Closing a succession nulls {@code succeeds_connection_id}, so a row answering here is a declaration still
     * standing, and that is exactly the population {@code fk_sso_connection_succeeds} restricts a delete over. Read
     * before anything destructive reaches the predecessor: its identity providers carry the {@code federated_identity}
     * rows the succession matches against, and Keycloak does not roll back.
     */
    List<SsoConnectionEntity> findByOrganizationIdAndSucceedsConnectionId(String organizationId,
            Long succeedsConnectionId);

    /**
     * The Organization's connections that have proved a Microsoft directory. Only these may vouch for a domain: the
     * stamp is the half of the proof an administrator cannot assert about themselves.
     */
    List<SsoConnectionEntity> findByOrganizationIdAndTenantProvedAtNotNull(String organizationId);

    /**
     * Stamps the Entra tenant proof, and only onto a row that does not already carry one.
     *
     * <p>
     * A conditional UPDATE rather than an entity save, because this runs on the first request of a sign-in window and
     * must never be able to fail a page load. Saving the entity would compare {@code @Version}, so two members of one
     * Organization signing in at the same moment - two pods, or the just-in-time filter's recently-seen map cold after
     * a deploy - would both read a null stamp, both write, and the loser would take an
     * {@code OptimisticLockingFailureException} straight through the servlet chain as a 500 on an ordinary page load.
     * The moment that is most likely is exactly the rollout, when every Entra connection is unproved and a whole
     * workforce signs in. Here the loser simply matches zero rows, which is the truth: somebody else recorded the same
     * proof a moment earlier.
     *
     * <p>
     * {@code provedAt} is bound as a plain parameter, carrying the service layer's {@code Clock} instant. Never SQL
     * {@code now()}: the application drives time, and SpEL would break the {@code Instant} converter.
     *
     * <p>
     * Deliberately leaves {@code version} and {@code updated_at} alone. This is not an edit an administrator made, and
     * not touching them keeps the stamp from colliding with a concurrent connection update. What that costs is that
     * such an update, having read the row before the stamp landed, writes its own older value back and drops the proof
     * - which the next sign-in re-records, and which errs towards unproved.
     */
    @Modifying
    @Query("""
            UPDATE sso_connection SET tenant_proved_at = :provedAt
            WHERE id = :id AND organization_id = :organizationId AND tenant_proved_at IS NULL
            """)
    void stampTenantProvedAt(@Param("organizationId") String organizationId, @Param("id") Long id,
            @Param("provedAt") Instant provedAt);

    /**
     * Records what the last brokered sign-in test through this connection said.
     *
     * <p>
     * A targeted UPDATE rather than an entity save, for the reason {@link #stampTenantProvedAt} is one: the verdict
     * arrives on its own request, from a browser holding no axonia session, and an administrator editing the connection
     * in another tab must not turn that into an optimistic-locking failure on a write whose ticket is already spent.
     * Leaving {@code version} and {@code updated_at} alone is what keeps the two apart - a test verdict is not an edit
     * the administrator made.
     *
     * <p>
     * The four values travel together as a {@link ConnectionTestUpdate} rather than as separate parameters, to stay
     * under PMD's {@code ExcessiveParameterList} threshold of 5. The timestamp stays outside that record as a plain
     * named parameter: Spring Data JDBC's SpEL parameter binding bypasses the {@code Instant} -> timestamp converter,
     * so {@code :#{#v.testedAt}} would reach the driver as an unparseable ISO string - the same reason
     * {@code UserRepository#updateAvatarOverride} keeps its timestamp out of the record it otherwise binds through
     * SpEL. The two enums do convert, exactly as {@code ReactionRepository#deletePlacement}'s do, and are stored as
     * their own names.
     */
    @Modifying
    @Query("""
            UPDATE sso_connection
            SET last_test_outcome = :#{#v.outcome}, last_test_detail = :#{#v.detail}, last_test_at = :testedAt
            WHERE id = :#{#v.connectionId} AND organization_id = :#{#v.organizationId}
            """)
    void stampTestResult(@Param("v") ConnectionTestUpdate v, @Param("testedAt") Instant testedAt);

    /**
     * Stamps what {@link SsoWatchUnit#check} just learned about one connection's SAML metadata descriptor URL: whether
     * it answered, and when that was asked. A targeted UPDATE rather than an entity save, for the same reason
     * {@link #stampTenantProvedAt} and {@link #stampTestResult} already are: an entity {@code save} compares
     * {@code @Version}, so one connection an administrator happens to be mid-editing would throw
     * {@code OptimisticLockingFailureException} on a write the administrator never conflicts with in substance - and
     * because this write is single-statement per connection rather than one save per organization inside one shared
     * transaction, a thrown lock on one connection can never roll back the stamp this same tick already committed for
     * another.
     *
     * <p>
     * {@code metadata_checked_at} moves to {@code checkedAt} on every call - the attempt happened regardless of its
     * outcome. {@code metadata_reachable} is set to the real outcome, {@code false} included: null stays reserved for
     * "never asked". {@code metadata_confirmed_at} moves to {@code checkedAt} only when {@code reachable} is true, and
     * is left exactly as it was otherwise - the {@code CASE} expression reads the column's own current value rather
     * than a value this method was handed, so a URL that stops answering ages the confirmation without erasing it.
     *
     * <p>
     * <strong>{@code AND saml_metadata_url = :#{#v.url}} guards a race the id alone cannot.</strong>
     * {@link SamlMetadataSource#fetch} can run for as long as the shared outbound client's read timeout, and dropping
     * this condition would let a stamp that started against one URL land after an administrator repointed the same
     * connection to a different one mid-fetch - writing {@code metadata_reachable = true} and moving
     * {@code metadata_confirmed_at} to describe a URL the row no longer holds, which is exactly the lie
     * {@code SsoConnectionService#withDescriptor} clears these same three columns to prevent whenever the URL itself
     * changes. With the guard, a repoint mid-fetch makes this UPDATE match zero rows: nothing is stamped for that
     * connection this tick, and the freshness columns are left exactly where they were until the next tick re-reads the
     * now-current URL and checks it correctly. This errs toward stale rather than toward wrong, the same direction
     * {@link #stampTenantProvedAt} errs in when its own race matches zero rows.
     *
     * <p>
     * The four values travel together as a {@link MetadataCheckUpdate} rather than as separate parameters, to stay
     * under PMD's {@code ExcessiveParameterList} threshold of 5, exactly as {@link #stampTestResult}'s
     * {@link ConnectionTestUpdate} does. {@code checkedAt} stays outside that record as a plain named parameter: Spring
     * Data JDBC's SpEL parameter binding bypasses the {@code Instant} -> timestamp converter, so
     * {@code :#{#v.checkedAt}} would reach the driver as an unparseable ISO string - the same reason
     * {@link #stampTestResult} keeps its own timestamp out of {@link ConnectionTestUpdate}. {@code reachable} and
     * {@code url} both convert fine through SpEL, exactly as {@link #stampTestResult}'s two enums do. Never SQL
     * {@code now()}: {@code checkedAt} carries {@link SsoWatchUnit}'s injected {@code Clock} instant.
     *
     * <p>
     * Deliberately leaves {@code version} and {@code updated_at} alone, exactly as {@link #stampTenantProvedAt} and
     * {@link #stampTestResult} do: a background watch confirming a URL still answers is not an edit an administrator
     * made.
     */
    @Modifying
    @Query("""
            UPDATE sso_connection
            SET metadata_reachable = :#{#v.reachable}, metadata_checked_at = :checkedAt,
                metadata_confirmed_at = CASE WHEN :#{#v.reachable} THEN :checkedAt ELSE metadata_confirmed_at END
            WHERE id = :#{#v.connectionId} AND organization_id = :#{#v.organizationId}
                  AND saml_metadata_url = :#{#v.url}
            """)
    void stampMetadataCheck(@Param("v") MetadataCheckUpdate v, @Param("checkedAt") Instant checkedAt);

    /**
     * Records which expiry threshold {@link SsoWatchUnit#check} just warned about for one connection's OIDC credential
     * - or clears it back to null, though nothing calls this with a null today; {@code OidcCredentialSource#recordedOn}
     * clears the column directly as part of the write it already performs, rather than through this method.
     *
     * <p>
     * A targeted UPDATE rather than an entity save, for the same reason {@link #stampMetadataCheck} already is: this
     * runs from the same unguarded, transaction-free loop {@link SsoWatchUnit#check} shares with the metadata question,
     * against a connection an administrator may be mid-editing in another tab, and a background stamp must never turn
     * into an {@code OptimisticLockingFailureException} on a write the administrator never conflicts with in substance.
     * No timestamp travels with it, so unlike {@link #stampMetadataCheck} and {@link #stampTestResult} there is no SpEL
     * versus plain-parameter distinction to draw here: all three values bind as plain named parameters. Three
     * parameters stays well under PMD's {@code ExcessiveParameterList} threshold of 5, so no parameter object is
     * warranted the way {@link MetadataCheckUpdate} and {@link ConnectionTestUpdate} are.
     *
     * <p>
     * Deliberately leaves {@code version} and {@code updated_at} alone, exactly as {@link #stampMetadataCheck} does: a
     * background watch deciding a warning has gone out is not an edit an administrator made.
     */
    @Modifying
    @Query("""
            UPDATE sso_connection SET expiry_warned_threshold_days = :thresholdDays
            WHERE id = :id AND organization_id = :organizationId
            """)
    void stampExpiryWarning(@Param("organizationId") String organizationId, @Param("id") Long id,
            @Param("thresholdDays") Integer thresholdDays);
}

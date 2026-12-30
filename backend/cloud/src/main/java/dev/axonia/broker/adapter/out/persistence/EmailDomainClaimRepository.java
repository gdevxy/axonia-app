package dev.axonia.broker.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

public interface EmailDomainClaimRepository extends CrudRepository<EmailDomainClaimEntity, Long> {

    List<EmailDomainClaimEntity> findByOrganizationIdOrderByDomain(String organizationId);

    Optional<EmailDomainClaimEntity> findByOrganizationIdAndDomain(String organizationId, String domain);

    /**
     * The domains this Organization has actually proved. Scoped by {@code organization_id} rather than left to row
     * level security alone: this is the set that decides what reaches Keycloak, so it fails closed even on a connection
     * whose {@code app.current_org} was never set.
     */
    @Query("SELECT domain FROM sso_email_domain_claim "
            + "WHERE organization_id = :org AND verified_at IS NOT NULL ORDER BY domain")
    List<String> findVerifiedDomains(@Param("org") String org);

    /**
     * Every claim one connection vouched for. The revocation path when its tenant stamp is cleared.
     *
     * <p>
     * Scoped by {@code organization_id} as well as by the connection, for {@link #findVerifiedDomains}' reason: this
     * decides what a repoint un-verifies, so it fails closed on a connection whose {@code app.current_org} was never
     * set rather than leaning on row level security alone. Under {@code jdbc:tc} the tests connect as the schema owner,
     * who bypasses RLS by ownership, so nothing here would ever say the unscoped form was wrong. The caller always
     * holds the Organization: a connection is only ever repointed through an Organization-scoped write.
     */
    List<EmailDomainClaimEntity> findByOrganizationIdAndVouchedByConnectionId(String organizationId,
            Long ssoConnectionId);

    long countByOrganizationId(String organizationId);

    void deleteByOrganizationIdAndDomain(String organizationId, String domain);
}

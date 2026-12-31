package dev.axonia.broker.adapter.out.persistence;

import java.util.Set;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.EnterpriseWorkforce;

/**
 * The people whose only place on axonia is inside an enterprise: an active {@code identity_user} row in an ENTERPRISE
 * Organization and no active one in a HUB (V110's {@code enterprise_only_membership}, as V111 corrected it). They are
 * the enterprise's workforce, and have a platform account only when they own it
 * ({@link dev.axonia.broker.api.AccountOwnership}), which this does not know.
 *
 * <p>
 * The backfill asks a wider question, answered by V112's {@code enterprise_identity_without_hub}: see
 * {@link #subjectsWithAnyEnterpriseIdentity()}.
 *
 * <p>
 * The question crosses Organizations, so it runs on the {@code tenantDiscoveryJdbcClient} pool, whose role V110 grants
 * that view and nothing more of {@code identity_user}. The primary pool is pinned to one {@code app.current_org} and
 * would answer from a single tenant's rows.
 */
@Component
public class EnterpriseOnlyMemberships implements EnterpriseWorkforce {

    private final JdbcClient jdbc;

    EnterpriseOnlyMemberships(@Qualifier("tenantDiscoveryJdbcClient") JdbcClient jdbc) {

        this.jdbc = jdbc;
    }

    /**
     * Every person with an enterprise identity, active or not, and no active hub one, read once for a whole backfill
     * rather than once per person it walks. A SCIM-deprovisioned employee keeps an enabled Keycloak user and its
     * Organization membership, so the realm cannot tell them from a person who signed up alone; the backfill counts
     * them as workforce, as the sign-in writer does while Keycloak still lists them in the enterprise.
     */
    @Override
    public Set<String> subjectsWithAnyEnterpriseIdentity() {

        return Set.copyOf(jdbc.sql("SELECT subject FROM enterprise_identity_without_hub").query(String.class).list());
    }

    /** Whether this one person is such a person. */
    boolean includes(String subject) {

        return Boolean.TRUE
                .equals(jdbc.sql("SELECT EXISTS (SELECT 1 FROM enterprise_only_membership WHERE subject = :subject)")
                        .param("subject", subject).query(Boolean.class).single());
    }
}

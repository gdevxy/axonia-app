package dev.axonia.broker.adapter.out.persistence;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who V110's {@code enterprise_only_membership}, as V111 corrected it, and V112's
 * {@code enterprise_identity_without_hub} name, against real Postgres. This slice connects as the table owner, so it
 * proves the views' semantics and nothing about their grants; {@code PlatformAccountRlsTest} reads them as the
 * tenant-discovery role.
 */
class EnterpriseOnlyMembershipsTest extends JdbcTestSupport {

    private static final String ENTERPRISE = "eom-enterprise";

    private static final String OTHER_ENTERPRISE = "eom-other-enterprise";

    private static final String HUB = "eom-hub";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private EnterpriseOnlyMemberships sut;

    @BeforeEach
    void seed() {

        sut = new EnterpriseOnlyMemberships(JdbcClient.create(jdbc));
        organization(ENTERPRISE, "ENTERPRISE");
        organization(OTHER_ENTERPRISE, "ENTERPRISE");
        organization(HUB, "HUB");
        membership(ENTERPRISE, "eom-employee", true);
        membership(OTHER_ENTERPRISE, "eom-employee", true);
        membership(ENTERPRISE, "eom-also-in-a-hub", true);
        membership(HUB, "eom-also-in-a-hub", true);
        membership(ENTERPRISE, "eom-left-the-hub", true);
        membership(HUB, "eom-left-the-hub", false);
        membership(HUB, "eom-hub-only", true);
        membership(ENTERPRISE, "eom-deprovisioned", false);
        membership(ENTERPRISE, "eom-deprovisioned-hubber", false);
        membership(HUB, "eom-deprovisioned-hubber", true);
        membership(ENTERPRISE, null, true);
    }

    /**
     * A SCIM delete leaves the Keycloak user enabled and in the Organization, so for the backfill a deprovisioned
     * employee still counts (V112); an active hub membership still takes anybody out.
     */
    @Test
    void namesEveryoneWithAnyEnterpriseIdentityAndNoActiveHubOne() {

        assertThat(sut.subjectsWithAnyEnterpriseIdentity()).filteredOn(subject -> subject.startsWith("eom-"))
                .containsExactlyInAnyOrder("eom-employee", "eom-left-the-hub", "eom-deprovisioned");
    }

    @Test
    void tellsWhetherOnePersonIsSuch() {

        assertThat(sut.includes("eom-employee")).isTrue();
        assertThat(sut.includes("eom-also-in-a-hub")).isFalse();
        assertThat(sut.includes("eom-deprovisioned")).isFalse();
        assertThat(sut.includes("eom-deprovisioned-hubber")).isFalse();
        assertThat(sut.includes("eom-nobody")).isFalse();
    }

    private void organization(String id, String kind) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) "
                + "VALUES (:id, :id, :kind, now(), now())", Map.of("id", id, "kind", kind));
    }

    private void membership(String organizationId, String subject, boolean active) {

        var params = new HashMap<String, Object>();
        params.put("organization", organizationId);
        params.put("subject", subject);
        params.put("active", active);
        params.put("scim", organizationId + "-" + subject);
        jdbc.update("INSERT INTO identity_user (organization_id, user_id, display_name, active, scim_id, arrival, "
                + "created_at, updated_at, version) VALUES (:organization, :subject, 'Person', :active, :scim, "
                + "'SYNCED', now(), now(), 0)", params);
    }
}

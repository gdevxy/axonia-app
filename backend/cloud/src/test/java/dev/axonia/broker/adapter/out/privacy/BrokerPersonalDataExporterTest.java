package dev.axonia.broker.adapter.out.privacy;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ExportFragment;
import dev.axonia.shared.api.personaldata.ExportScope;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerPersonalDataExporterTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String TARGET = "broker-export-target";
    private static final String NEIGHBOUR = "broker-export-neighbour";
    private static final String CONNECTION_NAME = "Exporter Test Connection";
    private static final String MATCHED_ADDRESS = "target@exporter-test.example";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private BrokerPersonalDataExporter exporter;

    @BeforeEach
    void seedBothMembers() {

        var connectionId = seedSsoConnection();
        seedSuccessionLink(connectionId, TARGET, MATCHED_ADDRESS);
        seedSuccessionLink(connectionId, NEIGHBOUR, "neighbour@exporter-test.example");
        seedPlatformAccount(TARGET, "Target Person");
        seedPlatformAccount(NEIGHBOUR, "Neighbour Person");
    }

    @Test
    void memberScopedExportCarriesOnlyTheMembersOwnLinkAndAccount() {

        // when
        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        // then
        assertThat(fragment.fileName()).isEqualTo("identity.json");
        assertThat(fragment.mediaKeys()).isEmpty();
        assertThat(rowsOf(fragment, "sso_succession_link")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("user_id", TARGET).containsEntry("matched_address", MATCHED_ADDRESS));
        assertThat(rowsOf(fragment, "platform_account")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("display_name", "Target Person"));
    }

    /** An account belongs to no Organization, so a tenant's administrator never receives one. */
    @Test
    void organizationScopedExportCarriesEveryMembersLinkAndNoAccount() {

        // when
        var fragment = exporter.export(new ExportScope.WholeOrganization(ORG));

        // then
        assertThat(rowsOf(fragment, "sso_succession_link")).hasSize(2);
        assertThat(rowsOf(fragment, "platform_account")).isEmpty();
    }

    /** Every succession link is rooted at an Organization, so a person's own export carries the account alone. */
    @Test
    void personScopedExportCarriesTheAccountAndNoLink() {

        // when
        var fragment = exporter.export(new ExportScope.Person(TARGET));

        // then
        assertThat(fragment.fileName()).isEqualTo("identity.json");
        assertThat(fragment.payload()).containsOnlyKeys("platform_account");
        assertThat(rowsOf(fragment, "platform_account")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("email", TARGET + "@example.test"));
    }

    /**
     * The row keys are the whole contract of the file a member downloads, so they are asserted exhaustively: a raw
     * connection id means nothing to the person reading it, so the link carries the connection's display name instead.
     */
    @Test
    void everyTableEmitsExactlyTheFactsItsFootprintNames() {

        // when
        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        // then
        assertEmitsExactly(fragment);
        assertThat(rowsOf(fragment, "sso_succession_link")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("connection", CONNECTION_NAME));
    }

    private static void assertEmitsExactly(ExportFragment fragment) {

        assertThat(rowsOf(fragment, "sso_succession_link")).isNotEmpty()
                .allSatisfy(row -> assertThat(row).containsOnlyKeys("user_id", "matched_address", "matched_by",
                        "linked_at", "created_at", "updated_at", "connection"));
        assertThat(rowsOf(fragment, "platform_account")).isNotEmpty().allSatisfy(row -> assertThat(row)
                .containsOnlyKeys("subject", "email", "display_name", "first_seen_at", "last_seen_at"));
    }

    private Long seedSsoConnection() {

        return jdbc.queryForObject(
                "INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                        + "keycloak_idp_alias, provider, health, created_at, updated_at, version) VALUES (:org, "
                        + "'OIDC', :name, 'ENABLED', 'exporter-test.example', 'exporter-test-alias', 'GENERIC_OIDC', "
                        + "'HEALTHY', now(), now(), 0) RETURNING id",
                Map.of("org", ORG, "name", CONNECTION_NAME), Long.class);
    }

    private void seedSuccessionLink(Long connectionId, String userId, String matchedAddress) {

        jdbc.update(
                "INSERT INTO sso_succession_link (organization_id, sso_connection_id, user_id, matched_address, "
                        + "matched_by, linked_at, created_at, updated_at, version) VALUES (:org, :connectionId, :user, "
                        + ":address, 'EMAIL', now(), now(), now(), 0)",
                Map.of("org", ORG, "connectionId", connectionId, "user", userId, "address", matchedAddress));
    }

    private void seedPlatformAccount(String subject, String displayName) {

        jdbc.update(
                "INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) "
                        + "VALUES (:subject, :email, :name, now(), now())",
                Map.of("subject", subject, "email", subject + "@example.test", "name", displayName));
    }
}

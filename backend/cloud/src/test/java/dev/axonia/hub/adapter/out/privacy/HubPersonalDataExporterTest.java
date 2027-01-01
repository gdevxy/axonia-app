package dev.axonia.hub.adapter.out.privacy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ExportScope;

import static org.assertj.core.api.Assertions.assertThat;

class HubPersonalDataExporterTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String TARGET = "target-user";
    private static final String NEIGHBOUR = "neighbour-user";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private HubPersonalDataExporter exporter;

    @Test
    void memberScopedExportCarriesOnlyInvitesTheMemberCreated() {

        seedInvite(TARGET, "target-code");
        seedInvite(NEIGHBOUR, "neighbour-code");

        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        assertThat(fragment.fileName()).isEqualTo("hub.json");
        var rows = rowsOf(fragment, "community_invite");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("created_by", TARGET).containsOnlyKeys("created_by", "expires_at",
                "max_uses", "use_count", "revoked_at", "created_at", "updated_at");
    }

    @Test
    void organizationScopedExportCarriesEveryMembersInvites() {

        seedInvite(TARGET, "target-code");
        seedInvite(NEIGHBOUR, "neighbour-code");

        var fragment = exporter.export(new ExportScope.WholeOrganization(ORG));

        assertThat(rowsOf(fragment, "community_invite")).hasSize(2);
    }

    /**
     * The key-set equality above would still pass the day somebody re-adds {@code code} to the projection alongside
     * another column and simply updates the expected set to match. {@code code} is a live, redeemable invite secret, so
     * this export must never be the way it leaks, and that guarantee earns its own assertion.
     */
    @Test
    void theRedeemableInviteCodeNeverLeavesTheExport() {

        seedInvite(TARGET, "target-code");

        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        assertThat(rowsOf(fragment, "community_invite").get(0))
                .describedAs("community_invite.code is a live, redeemable invite secret - "
                        + "an export must never hand out a working credential")
                .doesNotContainKey("code");
    }

    private void seedInvite(String createdBy, String code) {

        jdbc.update(
                "INSERT INTO community_invite (organization_id, code, created_by, use_count, created_at, "
                        + "updated_at, version) VALUES (:org, :code, :createdBy, 0, now(), now(), 0)",
                Map.of("org", ORG, "code", code, "createdBy", createdBy));
    }

    @Test
    void aNoticeIsExportedForWhomItIsMeant() {

        // given
        seedNotice(TARGET);
        seedNotice(NEIGHBOUR);

        // when
        var own = exporter.export(new ExportScope.OneMember(ORG, TARGET));
        var everybodys = exporter.export(new ExportScope.WholeOrganization(ORG));

        // then
        assertThat(rowsOf(own, "company_space_notice")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("subject", TARGET).containsOnlyKeys("subject", "community_name", "created_at"));
        assertThat(rowsOf(everybodys, "company_space_notice")).hasSize(2);
    }

    private void seedNotice(String subject) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Northwind', "
                + "'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING", Map.of("org", ORG));
        jdbc.update("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at) "
                + "VALUES (:org, :subject, 'Platform Guild', now())", Map.of("org", ORG, "subject", subject));
    }
}

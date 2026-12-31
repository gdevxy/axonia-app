package dev.axonia.departure.adapter.out.privacy;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.MemberErasure;

import static org.assertj.core.api.Assertions.assertThat;

/** What becomes of a departure when its person or its Organization exports or erases. */
class DeparturePrivacyTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String OTHER_ORG = "departure-privacy-other";
    private static final String TARGET = "target-user";
    private static final String NEIGHBOUR = "neighbour-user";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private DeparturePersonalDataExporter exporter;

    @Autowired
    private DepartureMemberDataEraser eraser;

    @BeforeEach
    void seedOrganizations() {

        List.of(ORG, OTHER_ORG)
                .forEach(organizationId -> jdbc.update(
                        "INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Company', "
                                + "'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING",
                        Map.of("org", organizationId)));
    }

    @Test
    void aMembersExportCarriesTheirOwnDeparture() {

        // given
        departed(ORG, TARGET);
        departed(ORG, NEIGHBOUR);

        // when
        var actual = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        // then
        assertThat(actual.fileName()).isEqualTo("departure.json");
        assertThat(rowsOf(actual, "organization_departure")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("subject", TARGET).containsOnlyKeys("subject", "reason",
                        "departed_at", "directory_off"));
    }

    @Test
    void anOrganizationsExportCarriesEveryDeparture() {

        // given
        departed(ORG, TARGET);
        departed(ORG, NEIGHBOUR);

        // when
        var actual = exporter.export(new ExportScope.WholeOrganization(ORG));

        // then
        assertThat(rowsOf(actual, "organization_departure")).hasSize(2);
    }

    @Test
    void anExportOutsideAnyOrganizationCarriesNone() {

        // when
        var actual = exporter.export(new ExportScope.Person(TARGET));

        // then
        assertThat(actual.fileName()).isEqualTo("departure.json");
        assertThat(actual.payload()).isEqualTo(Map.of());
    }

    @Test
    void erasingAMemberTakesTheirDepartureHereAlone() {

        // given
        departed(ORG, TARGET);
        departed(ORG, NEIGHBOUR);
        departed(OTHER_ORG, TARGET);

        // when
        var actual = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(TARGET)
                .surrogateId("erased:departure").erasedAt(Instant.EPOCH).build());

        // then
        assertThat(actual.deleted()).isOne();
        assertThat(jdbc.queryForList("SELECT organization_id || '/' || subject FROM organization_departure", Map.of(),
                String.class)).containsExactlyInAnyOrder(ORG + "/" + NEIGHBOUR, OTHER_ORG + "/" + TARGET);
    }

    private void departed(String organizationId, String subject) {

        jdbc.update(
                "INSERT INTO organization_departure (organization_id, subject, reason, departed_at) "
                        + "VALUES (:org, :subject, 'REMOVED', now())",
                Map.of("org", organizationId, "subject", subject));
    }

    @Test
    void aReturnIsExportedAndErasedWithItsPerson() {

        // given
        returned(ORG, TARGET);
        returned(ORG, NEIGHBOUR);

        // when
        var exported = exporter.export(new ExportScope.OneMember(ORG, TARGET));
        var erased = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(TARGET)
                .surrogateId("erased:return").erasedAt(Instant.EPOCH).build());

        // then
        assertThat(rowsOf(exported, "organization_return")).singleElement().satisfies(
                row -> assertThat(row).containsEntry("subject", TARGET).containsOnlyKeys("subject", "returned_at"));
        assertThat(erased.deleted()).isOne();
        assertThat(jdbc.queryForList("SELECT subject FROM organization_return", Map.of(), String.class))
                .containsExactly(NEIGHBOUR);
    }

    private void returned(String organizationId, String subject) {

        jdbc.update("INSERT INTO organization_return (organization_id, subject, returned_at) "
                + "VALUES (:org, :subject, now())", Map.of("org", organizationId, "subject", subject));
    }
}

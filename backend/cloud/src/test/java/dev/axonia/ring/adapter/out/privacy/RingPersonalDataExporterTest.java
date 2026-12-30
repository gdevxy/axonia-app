package dev.axonia.ring.adapter.out.privacy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ExportScope;

import static org.assertj.core.api.Assertions.assertThat;

class RingPersonalDataExporterTest extends CloudFootprintTestSupport {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private RingPersonalDataExporter exporter;

    @Test
    void aPersonsExportCarriesTheirOwnRingAlone() {

        // given
        wears("ring-target", "TEAL");
        wears("ring-neighbour", "GOLD");

        // when
        var actual = exporter.export(new ExportScope.Person("ring-target"));

        // then
        assertThat(actual.fileName()).isEqualTo("ring.json");
        assertThat(actual.payload()).extractingByKey("person_ring")
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.list(Map.class)).singleElement()
                .satisfies(row -> assertThat(row.get("ring")).isEqualTo("TEAL"));
    }

    @Test
    void aWholeOrganizationsExportCarriesNoRing() {

        // given
        wears("ring-target", "TEAL");

        // when
        var actual = exporter.export(new ExportScope.WholeOrganization("default"));

        // then
        assertThat(actual.payload()).isEqualTo(Map.of("person_ring", List.of()));
    }

    private void wears(String subject, String ring) {

        jdbc.update("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES (:s, :r, now(), now())",
                Map.of("s", subject, "r", ring));
    }
}

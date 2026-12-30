package dev.axonia.events.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CoreJdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

class HeldSessionReaderTest extends CoreJdbcTestSupport {

    private static final Instant JUNE_2023 = Instant.parse("2023-06-08T16:00:00Z");
    private static final Instant MARCH_2024 = Instant.parse("2024-03-14T17:00:00Z");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NamedParameterJdbcTemplate namedJdbc;

    private HeldSessionReader sut;

    @BeforeEach
    void setUp() {

        sut = new HeldSessionReader(namedJdbc);
    }

    @Test
    void earliestHeldAt_readsOnlyTheHeldSessionsOfTheOrganization() {

        // given
        var community = community("default");
        var march = session("default", community, "HELD", MARCH_2024);
        var june = session("default", community, "HELD", JUNE_2023);
        var planned = session("default", community, "SCHEDULED", JUNE_2023);
        var foreign = session("other-org", community("other-org"), "HELD", JUNE_2023);

        // then
        assertThat(sut.earliestHeldAt("default", List.of(march, june))).contains(JUNE_2023);
        assertThat(sut.earliestHeldAt("default", List.of(march, planned, foreign))).contains(MARCH_2024);
        assertThat(sut.earliestHeldAt("default", List.of(planned, foreign))).isEmpty();
        assertThat(sut.earliestHeldAt("default", List.of())).isEmpty();
    }

    private Long community(String org) {

        var kind = jdbc.queryForObject("INSERT INTO community_kind (organization_id, label, created_at, updated_at, "
                + "version) VALUES (?, 'HeldGuild', now(), now(), 0) RETURNING id", Long.class, org);
        return jdbc.queryForObject("INSERT INTO communities (organization_id, slug, name, kind_id, description, "
                + "status, created_at, updated_at, version) VALUES (?, 'held-guild', 'G', ?, '', 'ACTIVE', now(), "
                + "now(), 0) RETURNING id", Long.class, org, kind);
    }

    private Long session(String org, Long community, String status, Instant scheduledAt) {

        return jdbc.queryForObject(
                "INSERT INTO community_session (organization_id, community_id, status, "
                        + "scheduled_at, has_time, notes, recording_url, created_at, updated_at, version) "
                        + "VALUES (?, ?, ?, ?, true, '', '', now(), now(), 0) RETURNING id",
                Long.class, org, community, status, Timestamp.from(scheduledAt));
    }
}

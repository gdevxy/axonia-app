package dev.axonia.events.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CoreJdbcTestSupport;
import dev.axonia.events.api.SessionTalks;

import static org.assertj.core.api.Assertions.assertThat;

class TalkHistoryReaderTest extends CoreJdbcTestSupport {

    private static final String ORG = "talk-history";
    private static final String OTHER_ORG = "talk-history-other";
    private static final Instant MARCH = Instant.parse("2026-03-01T12:00:00Z");
    private static final Instant NOW = Instant.parse("2026-05-20T18:30:00Z");
    private static final Instant JUNE = Instant.parse("2026-06-01T12:00:00Z");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NamedParameterJdbcTemplate namedJdbc;

    private TalkHistoryReader sut;
    private Long guild;

    @BeforeEach
    void setUp() {

        sut = new TalkHistoryReader(namedJdbc);
        guild = community(ORG, "guild");
    }

    @Test
    void sessionsOf_readsTheTagsOfEachTalkFromItsTopicOrFromItself() {

        // given
        var session = session(ORG, guild, "HELD", MARCH, "Spring meetup");
        var section = section(session, 0);
        tag(slot(section, 0, "Own subject", null), "kafka", "postgres");
        slot(section, 1, "Runbooks", topic("sre"));
        slot(section(session, 1), 0, "Untagged", null);

        // when
        var actual = sut.sessionsOf(ORG, guild, NOW);

        // then
        assertThat(actual).containsExactly(new SessionTalks(session, "Spring meetup", MARCH, null, true, true,
                List.of(Set.of("kafka", "postgres"), Set.of("sre"), Set.of())));
    }

    @Test
    void sessionsOf_keepsHeldAndScheduledSessionsEarliestFirst() {

        // given
        var june = session(ORG, guild, "SCHEDULED", JUNE, null);
        var march = session(ORG, guild, "HELD", MARCH, "  ");
        session(ORG, guild, "CANCELLED", MARCH, "Called off");
        session(ORG, guild, "SKIPPED", MARCH, "Skipped");

        // when
        var actual = sut.sessionsOf(ORG, guild, NOW);

        // then
        assertThat(actual).containsExactly(new SessionTalks(march, null, MARCH, null, true, true, List.of()),
                new SessionTalks(june, null, JUNE, null, false, false, List.of()));
    }

    @Test
    void sessionsOf_aPlaceNobodyTookIsNoTalk() {

        // given
        var held = section(session(ORG, guild, "HELD", MARCH, null), 0);
        tag(slot(held, 0, "Speaker unknown", null), "imported");
        tag(slot(held, 1, " ", null), "never-filled");
        var planned = section(session(ORG, guild, "SCHEDULED", JUNE, null), 0);
        tag(slot(planned, 0, "Looking for a speaker", null), "open");
        var taken = slot(planned, 1, null, null);
        tag(taken, "taken");
        jdbc.update("INSERT INTO event_slot_presenter (slot_id, user_id) VALUES (?, 'speaker-1'), (?, 'speaker-2')",
                taken, taken);

        // when
        var actual = sut.sessionsOf(ORG, guild, NOW);

        // then
        assertThat(actual).extracting(SessionTalks::talks).containsExactly(List.of(Set.of("imported")),
                List.of(Set.of("taken")));
    }

    @Test
    void sessionsOf_staysInsideTheCommunityAndTheOrganization() {

        // given
        var other = community(ORG, "other");
        session(ORG, other, "HELD", MARCH, "Another community");
        var theirs = community(OTHER_ORG, "guild");
        session(OTHER_ORG, theirs, "HELD", MARCH, "Another organization");

        // then
        assertThat(sut.sessionsOf(ORG, guild, NOW)).isEmpty();
        assertThat(sut.sessionsOf(ORG, theirs, NOW)).isEmpty();
        assertThat(sut.sessionsOf(ORG, other, NOW)).hasSize(1);
    }

    @Test
    void sessionsOf_aTimedSessionIsOverOnceItsDurationHasRun() {

        // given
        timed(NOW.minus(Duration.ofMinutes(60)), 60);
        timed(NOW.minus(Duration.ofMinutes(59)), 60);
        timed(NOW.minus(Duration.ofMinutes(1)), null);
        timed(NOW, null);

        // then: just ended, under way, started without a duration, starting this instant
        assertThat(over()).containsExactly(true, false, true, false);
    }

    @Test
    void sessionsOf_anUntimedSessionLastsItsWholeDateInItsOwnZone() {

        // given: 19 May, then 20 May, whose midnight in Zurich is 22:00 UTC the day before
        untimed(Instant.parse("2026-05-18T22:00:00Z"), "Europe/Zurich", null);
        untimed(Instant.parse("2026-05-19T22:00:00Z"), "Europe/Zurich", null);

        // then
        assertThat(over()).containsExactly(true, false);
    }

    @Test
    void sessionsOf_anUntimedOccurrenceLastsItsDateInItsSeriesZone() {

        // given: 19 May in Los Angeles ends at 07:00 UTC on 20 May, in Auckland at 12:00 UTC on 19 May
        var evening = Instant.parse("2026-05-20T06:00:00Z");
        untimed(Instant.parse("2026-05-18T12:00:00Z"), null, series("Pacific/Auckland"));
        untimed(Instant.parse("2026-05-19T07:00:00Z"), null, series("America/Los_Angeles"));

        // when
        var actual = sut.sessionsOf(ORG, guild, evening);

        // then
        assertThat(actual).extracting(SessionTalks::over).containsExactly(true, false);
        assertThat(actual).extracting(SessionTalks::seriesTimeZone).containsExactly("Pacific/Auckland",
                "America/Los_Angeles");
    }

    @Test
    void sessionsOf_aOneOffHasNoSeriesZoneEvenWithItsOwn() {

        // given
        untimed(MARCH, "Europe/Zurich", null);

        // when
        var actual = sut.sessionsOf(ORG, guild, NOW);

        // then
        assertThat(actual).extracting(SessionTalks::seriesTimeZone).containsOnlyNulls();
    }

    private List<Boolean> over() {

        return sut.sessionsOf(ORG, guild, NOW).stream().map(SessionTalks::over).toList();
    }

    private void timed(Instant scheduledAt, Integer durationMinutes) {

        jdbc.update("UPDATE community_session SET duration_minutes = ? WHERE id = ?", durationMinutes,
                session(ORG, guild, "SCHEDULED", scheduledAt, null));
    }

    private void untimed(Instant scheduledAt, String zone, Long series) {

        jdbc.update(
                "UPDATE community_session SET has_time = false, time_zone = ?, series_id = ?, "
                        + "occurrence_date = DATE '2026-05-19' WHERE id = ?",
                zone, series, session(ORG, guild, "SCHEDULED", scheduledAt, null));
    }

    private Long series(String zone) {

        return insert(
                "INSERT INTO event_series (organization_id, community_id, title, cadence_count, cadence_unit, "
                        + "starts_on, time_zone, status, created_at, updated_at, version) "
                        + "VALUES (?, ?, 'Series', 1, 'WEEK', '2026-01-01', ?, 'ACTIVE', now(), now(), 0)",
                ORG, guild, zone);
    }

    private Long community(String org, String slug) {

        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Guild', now(), now(), 0) ON CONFLICT DO NOTHING", org);
        return insert("INSERT INTO communities (organization_id, slug, name, kind_id, description, status, "
                + "created_at, updated_at, version) VALUES (?, ?, 'G', "
                + "(SELECT min(id) FROM community_kind WHERE organization_id = ?), '', 'ACTIVE', now(), now(), 0)", org,
                slug, org);
    }

    private Long session(String org, Long community, String status, Instant scheduledAt, String title) {

        return insert(
                "INSERT INTO community_session (organization_id, community_id, status, scheduled_at, title, "
                        + "has_time, notes, recording_url, created_at, updated_at, version) "
                        + "VALUES (?, ?, ?, ?, ?, true, '', '', now(), now(), 0)",
                org, community, status, Timestamp.from(scheduledAt), title);
    }

    private Long section(Long session, int position) {

        jdbc.update("INSERT INTO event_section_type (organization_id, label, expects_presenter, created_at, "
                + "updated_at, version, icon, accent_color) VALUES (?, 'Talks', true, now(), now(), 0, 'mic', "
                + "'#123456') ON CONFLICT DO NOTHING", ORG);
        return insert(
                "INSERT INTO event_section (session_id, section_type_id, position) "
                        + "VALUES (?, (SELECT min(id) FROM event_section_type WHERE organization_id = ?), ?)",
                session, ORG, position);
    }

    private Long slot(Long section, int position, String title, Long topic) {

        return insert("INSERT INTO event_slot (section_id, position, title, topic_id, duration_minutes) "
                + "VALUES (?, ?, ?, ?, 20)", section, position, title, topic);
    }

    private void tag(Long slot, String... tags) {

        for (var tag : tags) {
            jdbc.update("INSERT INTO event_slot_tag (slot_id, tag) VALUES (?, ?)", slot, tag);
        }
    }

    private Long topic(String tag) {

        var topic = insert("INSERT INTO topic (organization_id, community_id, title, description, proposer_user_id, "
                + "status, created_at, updated_at, version) VALUES (?, ?, 'Topic', '', 'proposer', 'SCHEDULED', "
                + "now(), now(), 0)", ORG, guild);
        jdbc.update("INSERT INTO topic_tag (topic_id, tag) VALUES (?, ?)", topic, tag);
        return topic;
    }

    private Long insert(String sql, Object... args) {

        return jdbc.queryForObject(sql + " RETURNING id", Long.class, args);
    }
}

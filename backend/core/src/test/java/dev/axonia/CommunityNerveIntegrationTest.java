package dev.axonia;

import java.sql.Timestamp;
import java.time.Instant;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * The two reads behind the nerve through the real request stack: open to anyone in the organization, member or not, as
 * the schedule and the lobby are, and closed to every other organization.
 */
@CoreSpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("DEV")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Sql(scripts = "/sql/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class CommunityNerveIntegrationTest {

    private static final String ORG = "nerve-org";
    private static final String OTHER_ORG = "nerve-other-org";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Long guild;
    private Long quiet;
    private Long theirs;
    private Long session;
    private Long area;

    @BeforeAll
    void seed() {

        guild = community(ORG, "nerve-guild", "Guild", "ACTIVE");
        quiet = community(ORG, "nerve-quiet", "Quiet", "ACTIVE");
        session(ORG, community(ORG, "nerve-archived", "Archived", "ARCHIVED"));
        theirs = community(OTHER_ORG, "nerve-theirs", "Theirs", "ACTIVE");
        session(OTHER_ORG, theirs);
        session = session(ORG, guild);
        talk(session, "apache-kafka");
        jdbc.update("INSERT INTO expertise_tag_alias (organization_id, community_id, variant_tag, canonical_tag) "
                + "VALUES (?, ?, 'apache-kafka', 'kafka')", ORG, guild);
        area = insert("INSERT INTO expertise_named_area (organization_id, community_id, name) VALUES (?, ?, 'Data')",
                ORG, guild);
        jdbc.update("INSERT INTO expertise_named_area_tag (organization_id, community_id, named_area_id, "
                + "canonical_tag) VALUES (?, ?, ?, 'kafka')", ORG, guild, area);
    }

    @Test
    void anyoneInTheOrganizationReadsTheStrands() {

        // when
        var actual = get("/axonia/communities/nerve-guild/strands", ORG);

        // then
        assertThat(actual).hasStatusOk().bodyJson().isEqualTo(
                """
                        {
                          "named": true,
                          "strands": [{"key": "area:%d", "name": "Data", "talks": 1, "lastAt": "2026-01-31T23:30:00Z"}],
                          "sessions": [{"id": %d, "title": "Kickoff", "at": "2026-01-31T23:30:00Z", "seriesTimeZone": null, "state": "HELD",
                                        "talks": [{"strand": 0, "count": 1}]}],
                          "matching": {"subjects": [["kafka"]], "aliases": {"apache-kafka": "kafka"}}
                        }
                        """
                        .formatted(area, session),
                JsonCompareMode.STRICT);
    }

    @Test
    void anotherOrganizationsCommunityIsNotFound() {

        assertThat(get("/axonia/communities/nerve-guild/strands", OTHER_ORG)).hasStatus(404);
        assertThat(get("/axonia/communities/nerve-guild", OTHER_ORG)).hasStatus(404);
    }

    @Test
    void theRhythmHoldsTheActiveCommunitiesOfTheOrganizationOnly() {

        // when
        var actual = get("/axonia/lobby/rhythm", ORG);

        // then
        assertThat(actual).hasStatusOk().bodyJson().isEqualTo("""
                [
                  {"communityId": %d, "slug": "nerve-guild", "name": "Guild",
                   "months": [{"month": "2026-01", "sessions": 1}]},
                  {"communityId": %d, "slug": "nerve-quiet", "name": "Quiet", "months": []}
                ]
                """.formatted(guild, quiet), JsonCompareMode.STRICT);
        assertThat(get("/axonia/lobby/rhythm", OTHER_ORG)).bodyJson().extractingPath("$[*].communityId").asArray()
                .containsExactly(theirs.intValue());
    }

    @Test
    void neitherReadAnswersWithoutASignIn() {

        assertThat(mvc.get().uri("/axonia/communities/nerve-guild/strands")).hasStatus(401);
        assertThat(mvc.get().uri("/axonia/lobby/rhythm")).hasStatus(401);
    }

    private MvcTestResult get(String uri, String org) {

        return mvc.get().uri(uri).with(jwt().jwt(token -> token.subject("nerve-reader").claim("org", org))).exchange();
    }

    private Long community(String org, String slug, String name, String status) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) "
                + "VALUES (?, ?, 'ENTERPRISE', now(), now()) ON CONFLICT DO NOTHING", org, org);
        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Guild', now(), now(), 0) ON CONFLICT DO NOTHING", org);
        return insert(
                "INSERT INTO communities (organization_id, slug, name, description, status, kind_id, "
                        + "created_at, updated_at, version) VALUES (?, ?, ?, '', ?, "
                        + "(SELECT min(id) FROM community_kind WHERE organization_id = ?), now(), now(), 0)",
                org, slug, name, status, org);
    }

    private Long session(String org, Long community) {

        return insert(
                "INSERT INTO community_session (organization_id, community_id, status, scheduled_at, title, "
                        + "notes, recording_url, has_time, created_at, updated_at, version) "
                        + "VALUES (?, ?, 'HELD', ?, 'Kickoff', '', '', true, now(), now(), 0)",
                org, community, Timestamp.from(Instant.parse("2026-01-31T23:30:00Z")));
    }

    private void talk(Long session, String tag) {

        var type = insert("INSERT INTO event_section_type (organization_id, label, expects_presenter, created_at, "
                + "updated_at, version, icon, accent_color) VALUES (?, 'Talks', true, now(), now(), 0, 'mic', "
                + "'#123456')", ORG);
        var section = insert("INSERT INTO event_section (session_id, section_type_id, position) VALUES (?, ?, 0)",
                session, type);
        var slot = insert("INSERT INTO event_slot (section_id, position, title, duration_minutes) "
                + "VALUES (?, 0, 'Streams', 20)", section);
        jdbc.update("INSERT INTO event_slot_tag (slot_id, tag) VALUES (?, ?)", slot, tag);
    }

    private Long insert(String sql, Object... args) {

        return jdbc.queryForObject(sql + " RETURNING id", Long.class, args);
    }
}

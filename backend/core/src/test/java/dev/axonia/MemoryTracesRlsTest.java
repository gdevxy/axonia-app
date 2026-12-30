package dev.axonia;

import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.axonia.community.api.CommunityRhythm.HeldMonth;
import dev.axonia.community.api.spi.SessionShowcase;
import dev.axonia.community.application.CommunityRhythmService;
import dev.axonia.events.api.SessionTalks;
import dev.axonia.events.api.TalkHistory;
import dev.axonia.events.api.spi.ArtifactTrace;
import dev.axonia.events.api.spi.SessionTraceAccess;
import dev.axonia.recognition.api.ContributionLoveCounts;
import dev.axonia.recognition.api.ContributionType;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two bulk counts behind a memory's traces and the two reads behind the nerve, through the real {@code axonia_app}
 * role rather than the Testcontainers owner, which bypasses RLS by ownership: the owner-run slice tests prove the SQL
 * predicates, this proves another organization's loves and artifacts never count in production either, following
 * {@code CalendarFeedRlsTest}.
 */
@CoreSpringBootTest
@ActiveProfiles("DEV")
@Testcontainers
class MemoryTracesRlsTest {

    @Container
    static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    @DynamicPropertySource
    static void dataSourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.url", PG::getJdbcUrl);
        registry.add("spring.flyway.user", PG::getUsername);
        registry.add("spring.flyway.password", PG::getPassword);
        registry.add("spring.datasource.url", PG::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "axonia_app");
        registry.add("spring.datasource.password", () -> "axonia_app");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    private static final String OWN_ORG = "rls-traces-own";
    private static final String OTHER_ORG = "rls-traces-other";
    private static final long COMMUNITY_ID = 31L;
    private static final long SLOT_ID = 501L;
    private static final long SESSION_ID = 601L;

    /** Seeded once through the superuser, which bypasses RLS, so both organizations' rows genuinely exist. */
    private static final AtomicBoolean SEEDED = new AtomicBoolean(false);

    @Autowired
    private ContributionLoveCounts contributionLoveCounts;

    @Autowired
    private SessionTraceAccess sessionTraceAccess;

    @Autowired
    private TalkHistory talkHistory;

    @Autowired
    private CommunityRhythmService communityRhythmService;

    @Autowired
    private SessionShowcase sessionShowcase;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @BeforeEach
    void seedOnce() throws Exception {
        if (SEEDED.compareAndSet(false, true)) {
            try (var conn = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                    var stmt = conn.createStatement()) {
                seedLoves(stmt, OWN_ORG, 1);
                seedLoves(stmt, OTHER_ORG, 2);
                seedArtifact(stmt, OWN_ORG, 3);
                seedArtifact(stmt, OTHER_ORG, 5);
                seedArtifact(stmt, OTHER_ORG, 7);
                seedHeldSession(stmt);
            }
        }
    }

    @Test
    void theConnectionIsTheLeastPrivilegedRoleNotTheSchemaOwner() {

        assertThat(jdbc.queryForObject("SELECT current_user", Map.of(), String.class)).isEqualTo("axonia_app");
    }

    @Test
    void anOrganizationCountsOnlyItsOwnLovesAndArtifacts() {

        // when
        var loves = OrganizationScope.runAs(OWN_ORG,
                () -> contributionLoveCounts.countFor(OWN_ORG, ContributionType.SLOT_PRESENTED, List.of(SLOT_ID)));
        var traces = OrganizationScope.runAs(OWN_ORG,
                () -> sessionTraceAccess.artifactTraces(OWN_ORG, COMMUNITY_ID, List.of(SESSION_ID)));

        // then
        assertThat(loves).containsExactly(Map.entry(SLOT_ID, 1L));
        assertThat(traces).containsExactly(Map.entry(SESSION_ID, new ArtifactTrace(1, 3)));
    }

    /** Even a query naming the other organization outright reads nothing from inside another organization's scope. */
    @Test
    void anotherOrganizationsScopeCannotCountThem() {

        // when
        var loves = OrganizationScope.runAs(OTHER_ORG,
                () -> contributionLoveCounts.countFor(OWN_ORG, ContributionType.SLOT_PRESENTED, List.of(SLOT_ID)));
        var traces = OrganizationScope.runAs(OTHER_ORG,
                () -> sessionTraceAccess.artifactTraces(OWN_ORG, COMMUNITY_ID, List.of(SESSION_ID)));

        // then
        assertThat(loves).isEmpty();
        assertThat(traces).isEmpty();
    }

    @Test
    void aTalkHistoryIsReadableFromItsOwnOrganizationOnly() {

        // when
        var own = OrganizationScope.runAs(OWN_ORG, () -> talkHistory.sessionsOf(OWN_ORG, COMMUNITY_ID, Instant.now()));
        var other = OrganizationScope.runAs(OTHER_ORG,
                () -> talkHistory.sessionsOf(OWN_ORG, COMMUNITY_ID, Instant.now()));

        // then
        assertThat(own).extracting(SessionTalks::talks).containsExactly(List.of(Set.of("kafka")));
        assertThat(other).isEmpty();
    }

    /** The rhythm reads its organization off the token, so each call is a signed-in request of that organization. */
    @Test
    void aRhythmHoldsTheCommunitiesOfItsOwnOrganizationOnly() {

        // when
        var own = signedInTo(OWN_ORG, communityRhythmService::rhythm);
        var other = signedInTo(OTHER_ORG, communityRhythmService::rhythm);
        var foreignMonths = signedInTo(OTHER_ORG, () -> sessionShowcase.heldMonths(Set.of(COMMUNITY_ID)));
        var foreignRows = signedInTo(OTHER_ORG,
                () -> jdbc.queryForObject("SELECT count(*) FROM community_session WHERE community_id = :id",
                        Map.of("id", COMMUNITY_ID), Long.class));

        // then
        assertThat(own).singleElement().satisfies(rhythm -> {
            assertThat(rhythm.communityId()).isEqualTo(COMMUNITY_ID);
            assertThat(rhythm.months()).singleElement().extracting(HeldMonth::sessions).isEqualTo(1L);
        });
        assertThat(other).isEmpty();
        assertThat(foreignMonths).isEmpty();
        assertThat(foreignRows).isZero();
    }

    private static <T> T signedInTo(String organizationId, Supplier<T> read) {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject("rls-reader").claim("org", organizationId)
                .build();
        var context = SecurityContextHolder.getContext();
        var previous = context.getAuthentication();
        context.setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            return read.get();
        } finally {
            context.setAuthentication(previous);
        }
    }

    private static void seedHeldSession(Statement stmt) throws Exception {

        stmt.execute("""
                WITH kind AS (
                    INSERT INTO community_kind (organization_id, label, created_at, updated_at, version)
                    VALUES ('%1$s', 'Guild', now(), now(), 0) RETURNING id
                ), guild AS (
                    INSERT INTO communities (id, organization_id, slug, name, kind_id, description, status,
                            created_at, updated_at, version)
                    SELECT %2$d, '%1$s', 'traces', 'Traces', id, '', 'ACTIVE', now(), now(), 0 FROM kind RETURNING id
                ), session AS (
                    INSERT INTO community_session (organization_id, community_id, status, scheduled_at, has_time,
                            notes, recording_url, created_at, updated_at, version)
                    SELECT '%1$s', id, 'HELD', now(), true, '', '', now(), now(), 0 FROM guild RETURNING id
                ), type AS (
                    INSERT INTO event_section_type (organization_id, label, expects_presenter, icon, accent_color,
                            created_at, updated_at, version)
                    VALUES ('%1$s', 'Talks', true, 'mic', '#123456', now(), now(), 0) RETURNING id
                ), section AS (
                    INSERT INTO event_section (session_id, section_type_id, position)
                    SELECT session.id, type.id, 0 FROM session, type RETURNING id
                ), slot AS (
                    INSERT INTO event_slot (section_id, position, title, duration_minutes)
                    SELECT id, 0, 'Streams', 20 FROM section RETURNING id
                )
                INSERT INTO event_slot_tag (slot_id, tag) SELECT id, 'kafka' FROM slot
                """.formatted(OWN_ORG, COMMUNITY_ID));
    }

    private static void seedLoves(Statement stmt, String organizationId, int count) throws Exception {

        stmt.execute("""
                INSERT INTO recognized_contribution (organization_id, contribution_type, contribution_id, community_id,
                        title, occurred_at, created_at, updated_at, version)
                VALUES ('%s', 'SLOT_PRESENTED', %d, %d, 'Talk', now(), now(), now(), 0)
                """.formatted(organizationId, SLOT_ID, COMMUNITY_ID));
        for (var i = 0; i < count; i++) {
            stmt.execute("""
                    INSERT INTO contribution_love (organization_id, recognized_contribution_id, lover_user_id,
                            created_at, updated_at, version)
                    SELECT organization_id, id, 'lover-%d', now(), now(), 0 FROM recognized_contribution
                     WHERE organization_id = '%s' AND contribution_id = %d
                    """.formatted(i, organizationId, SLOT_ID));
        }
    }

    private static void seedArtifact(Statement stmt, String organizationId, int loves) throws Exception {

        stmt.execute("""
                INSERT INTO artifact (organization_id, community_id, type_id, title, description, url,
                        contributor_user_id, provenance_session_id, status, search_document, created_at, updated_at,
                        version, love_count)
                VALUES ('%s', %d, 1, 'T', 'd', 'https://example.com', 'author', %d, 'ACTIVE', 'doc', now(), now(), 0,
                        %d)
                """.formatted(organizationId, COMMUNITY_ID, SESSION_ID, loves));
    }
}

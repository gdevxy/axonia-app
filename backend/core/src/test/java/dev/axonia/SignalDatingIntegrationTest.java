package dev.axonia;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.events.api.CreateOneOffRequest;
import dev.axonia.events.api.ProposeTopicRequest;
import dev.axonia.events.api.RaiseActionItemRequest;
import dev.axonia.events.api.RecordSlotRequest;
import dev.axonia.events.api.ScheduledAt;
import dev.axonia.events.api.SectionTemplate;
import dev.axonia.events.api.TopicKind;
import dev.axonia.events.application.ActionItemService;
import dev.axonia.events.application.CloseSessionRequest;
import dev.axonia.events.application.EditSlotRequest;
import dev.axonia.events.application.SessionDeletionService;
import dev.axonia.events.application.SessionService;
import dev.axonia.events.application.SlotService;
import dev.axonia.events.application.TopicService;
import dev.axonia.events.application.UpdateSessionRequest;
import dev.axonia.events.application.UpdateTopicRequest;
import dev.axonia.expertise.application.ExpertiseCurationService;
import dev.axonia.expertise.domain.SourceType;
import dev.axonia.knowledge.api.AttachResourceRequest;
import dev.axonia.knowledge.api.CreateArtifactRequest;
import dev.axonia.knowledge.api.ProvenanceRequest;
import dev.axonia.knowledge.application.ArtifactCreditService;
import dev.axonia.knowledge.application.ArtifactService;
import dev.axonia.knowledge.application.ChangeContributorRequest;
import dev.axonia.knowledge.application.ResourceService;
import dev.axonia.knowledge.application.UpdateArtifactRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A signal says when somebody did something, so its date is the activity's and never the moment a row was written. Each
 * case drives the real services across the module boundaries and reads the projection they leave.
 */
@CoreSpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = "/sql/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class SignalDatingIntegrationTest {

    private static final String ORG = "default";
    private static final String ORGANIZER = "signal-dating-organizer";
    private static final String COLLEAGUE = "signal-dating-colleague";
    private static final Instant MARCH_2024 = Instant.parse("2024-03-14T17:00:00Z");
    private static final Instant JUNE_2023 = Instant.parse("2023-06-08T16:00:00Z");
    private static final Instant LONG_AGO = Instant.parse("2025-02-01T08:00:00Z");
    private static final AtomicInteger COMMUNITIES = new AtomicInteger();

    @Autowired
    private SessionService sessions;

    @Autowired
    private SessionDeletionService deletion;

    @Autowired
    private SlotService slots;

    @Autowired
    private ArtifactService artifacts;

    @Autowired
    private ArtifactCreditService credit;

    @Autowired
    private ResourceService resources;

    @Autowired
    private TopicService topics;

    @Autowired
    private ActionItemService actionItems;

    @Autowired
    private ExpertiseCurationService curation;

    @Autowired
    private JdbcTemplate jdbc;

    private String slug;
    private long artifactTypeId;
    private long sectionTypeId;

    @BeforeEach
    void seedCommunity() {

        slug = "signal-dating-" + COMMUNITIES.incrementAndGet();
        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Community of Practice', now(), now(), 0) ON CONFLICT DO NOTHING", ORG);
        jdbc.update("INSERT INTO artifact_type (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Notes', now(), now(), 0) ON CONFLICT DO NOTHING", ORG);
        jdbc.update(
                "INSERT INTO event_section_type (organization_id, label, expects_presenter, created_at, "
                        + "updated_at, version) VALUES (?, 'Deep Dive', true, now(), now(), 0) ON CONFLICT DO NOTHING",
                ORG);
        artifactTypeId = jdbc.queryForObject("SELECT min(id) FROM artifact_type WHERE organization_id = ?", Long.class,
                ORG);
        sectionTypeId = jdbc.queryForObject("SELECT min(id) FROM event_section_type WHERE organization_id = ?",
                Long.class, ORG);
        var communityId = jdbc.queryForObject(
                "INSERT INTO communities (organization_id, slug, name, description, status, kind_id, created_at, "
                        + "updated_at, version) VALUES (?, ?, ?, '', 'ACTIVE', "
                        + "(SELECT min(id) FROM community_kind WHERE organization_id = ?), now(), now(), 0) RETURNING id",
                Long.class, ORG, slug, slug, ORG);
        seedMember(communityId, ORGANIZER, "ORGANIZER");
        seedMember(communityId, COLLEAGUE, "MEMBER");
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(ORGANIZER).claim("org", ORG).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void aTalkIsDatedWhenRecordedUntilItsSessionIsHeld() {

        var session = pastSession(MARCH_2024);
        var slot = talk(session);
        assertThat(dateOf(SourceType.SLOT, slot)).isCloseTo(Instant.now(), within(Duration.ofMinutes(5)));

        close(session);

        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(MARCH_2024);
    }

    @Test
    void aTalkOfAnUpcomingSessionKeepsItsRecordedDateThroughEveryEdit() {

        var session = pastSession(Instant.now().plus(Duration.ofDays(60)));
        var slot = talk(session);
        jdbc.update("UPDATE event_slot SET recorded_at = ? WHERE id = ?", Timestamp.from(LONG_AGO), slot);

        slots.editSlot(session.id(), session.sectionId(), slot, retagged("rust"));
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(LONG_AGO);

        slots.removePresenter(session.id(), session.sectionId(), slot, ORGANIZER);
        assertThat(signals(SourceType.SLOT, slot)).isZero();

        slots.addPresenter(session.id(), session.sectionId(), slot, COLLEAGUE);
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(LONG_AGO);
    }

    @Test
    void aTalkAddedToAHeldSessionIsDatedByTheSession() {

        var session = pastSession(MARCH_2024);
        close(session);

        assertThat(dateOf(SourceType.SLOT, talk(session))).isEqualTo(MARCH_2024);
    }

    @Test
    void movingAHeldSessionMovesItsTalksAndArtifacts() {

        var session = pastSession(MARCH_2024);
        var slot = talk(session);
        var artifact = artifact(null);
        attach(session, artifact, slot);
        close(session);

        sessions.update(session.id(), new UpdateSessionRequest(at(JUNE_2023), 60, null, null));

        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(JUNE_2023);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(JUNE_2023);
    }

    @Test
    void movingASessionNobodyHeldMovesNothing() {

        var session = pastSession(MARCH_2024);
        var slot = talk(session);
        var before = dateOf(SourceType.SLOT, slot);

        sessions.update(session.id(), new UpdateSessionRequest(at(JUNE_2023), 60, null, null));

        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(before);
    }

    @Test
    void anArtifactFollowsTheEarliestHeldSessionItIsLinkedTo() {

        var artifact = artifact(null);
        var added = createdAt("artifact", artifact);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(added);

        var march = pastSession(MARCH_2024);
        close(march);
        attach(march, artifact, null);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);

        var june = pastSession(JUNE_2023);
        attach(june, artifact, null);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).as("June is not held yet").isEqualTo(MARCH_2024);
        close(june);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(JUNE_2023);

        resources.detach(slug, june.id(), artifact, null);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);
        resources.detach(slug, march.id(), artifact, null);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(added);
        assertThat(createdAt("artifact", artifact)).as("the Library still shows when it was added").isEqualTo(added);
    }

    @Test
    void anArtifactThatOnlyCameFromASessionFollowsItToo() {

        var session = pastSession(MARCH_2024);
        var artifact = artifact(new ProvenanceRequest(session.id(), null, "Recording"));
        close(session);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);

        resources.detach(slug, session.id(), artifact, null);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(createdAt("artifact", artifact));
    }

    @Test
    void anArtifactOlderThanTheSessionKeepsItsOwnDate() {

        var artifact = artifact(null);
        jdbc.update("UPDATE artifact SET created_at = ? WHERE id = ?", Timestamp.from(JUNE_2023), artifact);
        var session = pastSession(MARCH_2024);
        attach(session, artifact, null);

        close(session);

        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(JUNE_2023);
    }

    @Test
    void editingAnArtifactOrItsContributorLongAfterwardsKeepsItsDate() {

        var session = pastSession(MARCH_2024);
        close(session);
        var artifact = artifact(new ProvenanceRequest(session.id(), null, "Recording"));

        artifacts.edit(artifact,
                new UpdateArtifactRequest("Renamed", artifactTypeId, "https://example.test/n", "", Set.of("rust")));
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);

        credit.changeContributor(artifact, new ChangeContributorRequest(COLLEAGUE));
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);

        artifacts.archive(artifact);
        artifacts.restore(artifact);
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(MARCH_2024);
    }

    @Test
    void deletingASessionDropsItsTalksAndLeavesItsArtifactsOnTheirOwnDate() {

        var session = pastSession(MARCH_2024);
        var slot = talk(session);
        var artifact = artifact(new ProvenanceRequest(session.id(), slot, "Recording"));

        deletion.delete(session.id());

        assertThat(signals(SourceType.SLOT, slot)).isZero();
        assertThat(dateOf(SourceType.ARTIFACT, artifact)).isEqualTo(createdAt("artifact", artifact));
    }

    @Test
    void curatingATagNeverMovesADate() {

        var session = pastSession(MARCH_2024);
        var slot = talk(session);
        close(session);

        curation.rename(slug, "kafka", "event-streaming");
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(MARCH_2024);

        curation.merge(slug, "event-streaming", "messaging");
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(MARCH_2024);

        curation.split(slug, "event-streaming");
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(MARCH_2024);

        curation.rename(slug, "event-streaming", "messaging");
        assertThat(signals(SourceType.SLOT, slot)).as("the two names folded into one").isEqualTo(1);
        assertThat(dateOf(SourceType.SLOT, slot)).isEqualTo(MARCH_2024);
    }

    @Test
    void aTopicIsDatedByItsProposalWhateverIsEditedSince() {

        var topic = topics
                .propose(slug, new ProposeTopicRequest(TopicKind.OFFER, "Consensus", "", List.of("raft"), null)).id();
        assertThat(dateOf(SourceType.TOPIC, topic)).isEqualTo(createdAt("topic", topic));
        jdbc.update("UPDATE topic SET created_at = ? WHERE id = ?", Timestamp.from(LONG_AGO), topic);

        topics.update(topic, new UpdateTopicRequest("Consensus", "", List.of("paxos")));
        assertThat(dateOf(SourceType.TOPIC, topic)).isEqualTo(LONG_AGO);

        topics.addSpeaker(topic, COLLEAGUE);
        assertThat(dateOf(SourceType.TOPIC, topic)).isEqualTo(LONG_AGO);
    }

    @Test
    void anActionItemIsDatedWhenItWasClosed() {

        var item = actionItems
                .raise(slug,
                        new RaiseActionItemRequest("Write it up", "", List.of("docs"), ORGANIZER, null, null, null))
                .id();
        jdbc.update("UPDATE action_item SET created_at = ? WHERE id = ?", Timestamp.from(LONG_AGO), item);

        actionItems.close(item);

        assertThat(dateOf(SourceType.ACTION_ITEM, item)).isCloseTo(Instant.now(), within(Duration.ofMinutes(5)));
    }

    private record PlannedSession(Long id, Long sectionId) {
    }

    private PlannedSession pastSession(Instant scheduledAt) {

        var session = sessions.createOneOff(slug, new CreateOneOffRequest("Guild", at(scheduledAt), null, 60,
                List.of(new SectionTemplate(sectionTypeId, "Talks", 30))));
        return new PlannedSession(session.id(), session.sections().getFirst().id());
    }

    private Long talk(PlannedSession session) {

        return slots
                .recordSlot(session.id(), session.sectionId(),
                        new RecordSlotRequest("Streams", 15, null, List.of(ORGANIZER), List.of("kafka", "messaging")))
                .slotId();
    }

    private Long artifact(ProvenanceRequest provenance) {

        return artifacts.capture(slug, new CreateArtifactRequest("Notes", artifactTypeId, "https://example.test/n", "",
                Set.of("kafka"), provenance, null)).id();
    }

    private void attach(PlannedSession session, Long artifactId, Long slotId) {

        resources.attach(slug, session.id(), new AttachResourceRequest(slotId, artifactId));
    }

    private void close(PlannedSession session) {

        sessions.close(session.id(), new CloseSessionRequest(true, false));
    }

    private static EditSlotRequest retagged(String tag) {

        return new EditSlotRequest("Streams", null, null, null, List.of(tag));
    }

    private static ScheduledAt at(Instant instant) {

        var local = instant.atOffset(ZoneOffset.UTC);
        return new ScheduledAt(local.toLocalDate(), local.toLocalTime(), "UTC");
    }

    private Instant dateOf(SourceType sourceType, Long sourceId) {

        var dates = jdbc.queryForList(
                "SELECT DISTINCT occurred_at FROM expertise_signal WHERE organization_id = ? AND source_type = ? "
                        + "AND source_id = ?",
                Timestamp.class, ORG, sourceType.name(), sourceId);
        assertThat(dates).as("one date for every signal of the source").hasSize(1);
        return dates.getFirst().toInstant();
    }

    private long signals(SourceType sourceType, Long sourceId) {

        return jdbc.queryForObject("SELECT count(*) FROM expertise_signal WHERE organization_id = ? "
                + "AND source_type = ? AND source_id = ?", Long.class, ORG, sourceType.name(), sourceId);
    }

    private Instant createdAt(String table, Long id) {

        return jdbc.queryForObject("SELECT created_at FROM " + table + " WHERE id = ?", Timestamp.class, id)
                .toInstant();
    }

    private void seedMember(long communityId, String userId, String role) {

        jdbc.update("INSERT INTO identity_user (organization_id, user_id, display_name, email, active, scim_id, "
                + "arrival, created_at, updated_at, version) VALUES (?, ?, ?, null, true, ?, 'SYNCED', now(), now(), "
                + "0) ON CONFLICT DO NOTHING", ORG, userId, userId, "scim-" + userId);
        jdbc.update("INSERT INTO memberships (organization_id, community_id, user_id, role, joined_at, updated_at, "
                + "version) VALUES (?, ?, ?, ?, now(), now(), 0)", ORG, communityId, userId, role);
    }
}

package dev.axonia.expertise.adapter.in.event;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.events.api.ActionItemClosed;
import dev.axonia.events.api.ActionItemReopened;
import dev.axonia.events.api.SessionHeldDateChanged;
import dev.axonia.events.api.SlotCleared;
import dev.axonia.events.api.SlotPresented;
import dev.axonia.events.api.TopicRemoved;
import dev.axonia.events.api.TopicTagsChanged;
import dev.axonia.expertise.application.ActivitySignals;
import dev.axonia.expertise.domain.SignalRow;
import dev.axonia.expertise.domain.SignalType;
import dev.axonia.expertise.domain.SourceType;
import dev.axonia.knowledge.api.ArtifactContributed;
import dev.axonia.knowledge.api.ArtifactRedated;
import dev.axonia.knowledge.api.ArtifactWithdrawn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ActivityProjectionListenerTest {

    private static final Instant HAPPENED = Instant.parse("2024-03-14T17:00:00Z");

    @Mock
    private ActivitySignals activitySignals;

    private ActivityProjectionListener listener;

    @BeforeEach
    void setUp() {

        listener = new ActivityProjectionListener(activitySignals);
    }

    // ── TopicTagsChanged ────────────────────────────────────────────────────

    @Test
    void topicWithSpeakers_creditsEverySpeaker() {

        var event = new TopicTagsChanged(10L, 1L, List.of("alice", "bob"), List.of("java", "spring"), HAPPENED);

        listener.on(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SignalRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(activitySignals).replaceSource(eq(1L), eq(SourceType.TOPIC), eq(10L), captor.capture());

        var rows = captor.getValue();
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.signalType()).isEqualTo(SignalType.OFFERED);
            assertThat(row.occurredAt()).isEqualTo(HAPPENED);
        });
        assertThat(rows).extracting(SignalRow::userId, SignalRow::rawTag).containsExactlyInAnyOrder(
                tuple("alice", "java"), tuple("alice", "spring"), tuple("bob", "java"), tuple("bob", "spring"));
    }

    @Test
    void topicWithoutSpeakers_deletesSource() {

        var event = new TopicTagsChanged(10L, 1L, List.of(), List.of("java"), HAPPENED);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.TOPIC, 10L);
    }

    @Test
    void topicWithSpeakersButNoTags_deletesSource() {

        var event = new TopicTagsChanged(10L, 1L, List.of("alice"), List.of(), HAPPENED);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.TOPIC, 10L);
    }

    // ── TopicRemoved ────────────────────────────────────────────────────────

    @Test
    void topicRemoved_deletesSource() {

        var event = new TopicRemoved(20L, 1L);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.TOPIC, 20L);
    }

    // ── SlotPresented ───────────────────────────────────────────────────────

    @Test
    void slotPresented_replacesSourceWithPresentedSignalsPerPresenterPerTag() {

        var event = new SlotPresented(30L, 1L, List.of("alice", "bob"), List.of("kafka", "arch"), HAPPENED);

        listener.on(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SignalRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(activitySignals).replaceSource(eq(1L), eq(SourceType.SLOT), eq(30L), captor.capture());

        var rows = captor.getValue();
        // 2 presenters × 2 tags = 4 rows
        assertThat(rows).hasSize(4);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.signalType()).isEqualTo(SignalType.PRESENTED);
            assertThat(row.occurredAt()).isEqualTo(HAPPENED);
        });
        assertThat(rows.stream().map(SignalRow::userId).distinct().toList()).containsExactlyInAnyOrder("alice", "bob");
        assertThat(rows.stream().map(SignalRow::rawTag).distinct().toList()).containsExactlyInAnyOrder("kafka", "arch");
    }

    @Test
    void slotPresented_emptyTags_deletesSource() {

        var event = new SlotPresented(30L, 1L, List.of("alice"), List.of(), HAPPENED);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.SLOT, 30L);
    }

    // ── SlotCleared ─────────────────────────────────────────────────────────

    @Test
    void slotCleared_deletesSource() {

        var event = new SlotCleared(40L, 1L);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.SLOT, 40L);
    }

    // ── ArtifactContributed ─────────────────────────────────────────────────

    @Test
    void artifactContributed_replacesSourceWithContributedSignalsPerTag() {

        var event = new ArtifactContributed(50L, 1L, "carol", List.of("testing", "java"), HAPPENED);

        listener.on(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SignalRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(activitySignals).replaceSource(eq(1L), eq(SourceType.ARTIFACT), eq(50L), captor.capture());

        var rows = captor.getValue();
        assertThat(rows).hasSize(2);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.userId()).isEqualTo("carol");
            assertThat(row.signalType()).isEqualTo(SignalType.CONTRIBUTED);
            assertThat(row.occurredAt()).isEqualTo(HAPPENED);
        });
        assertThat(rows.stream().map(SignalRow::rawTag).toList()).containsExactlyInAnyOrder("testing", "java");
    }

    @Test
    void artifactContributed_emptyTags_deletesSource() {

        var event = new ArtifactContributed(50L, 1L, "carol", List.of(), HAPPENED);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.ARTIFACT, 50L);
    }

    // ── ArtifactWithdrawn ───────────────────────────────────────────────────

    @Test
    void artifactWithdrawn_deletesSource() {

        var event = new ArtifactWithdrawn(60L, 1L);

        listener.on(event);

        verify(activitySignals).deleteSource(SourceType.ARTIFACT, 60L);
    }

    // ── ActionItemClosed ────────────────────────────────────────────────────

    @Test
    void closingAnAssignedActionItemWritesCompletedSignals() {

        listener.on(new ActionItemClosed(7L, 1L, "bob", List.of("green-it", "carbon"), HAPPENED));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SignalRow>> rows = ArgumentCaptor.forClass(List.class);
        verify(activitySignals).replaceSource(eq(1L), eq(SourceType.ACTION_ITEM), eq(7L), rows.capture());
        assertThat(rows.getValue()).allMatch(r -> r.userId().equals("bob") && r.signalType() == SignalType.COMPLETED
                && r.occurredAt().equals(HAPPENED));
        assertThat(rows.getValue().stream().map(SignalRow::rawTag).toList()).containsExactlyInAnyOrder("green-it",
                "carbon");
    }

    @Test
    void closingAnUnassignedOrUntaggedActionItemCreditsNoOne() {

        listener.on(new ActionItemClosed(7L, 1L, null, List.of("green-it"), HAPPENED));

        verify(activitySignals).deleteSource(SourceType.ACTION_ITEM, 7L);
    }

    @Test
    void closingAnAssignedActionItemWithNoTagsCreditsNoOne() {

        listener.on(new ActionItemClosed(7L, 1L, "bob", List.of(), HAPPENED));

        verify(activitySignals).deleteSource(SourceType.ACTION_ITEM, 7L);
    }

    // ── ActionItemReopened ──────────────────────────────────────────────────

    @Test
    void reopeningAnActionItemWithdrawsItsCompletedCredit() {

        listener.on(new ActionItemReopened(7L, 1L));

        verify(activitySignals).deleteSource(SourceType.ACTION_ITEM, 7L);
    }

    // ── Dates that move ─────────────────────────────────────────────────────

    @Test
    void aSessionsHeldDateMovesTheSignalsOfItsSlots() {

        listener.on(new SessionHeldDateChanged(5L, 1L, HAPPENED, List.of(30L, 31L)));

        verify(activitySignals).redateSources(SourceType.SLOT, List.of(30L, 31L), HAPPENED);
    }

    @Test
    void anArtifactsNewDateMovesItsSignals() {

        listener.on(new ArtifactRedated(50L, 1L, HAPPENED));

        verify(activitySignals).redateSources(SourceType.ARTIFACT, List.of(50L), HAPPENED);
    }
}

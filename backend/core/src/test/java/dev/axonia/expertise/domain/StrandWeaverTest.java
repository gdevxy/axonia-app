package dev.axonia.expertise.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.axonia.expertise.domain.CommunityStrands.Matching;
import dev.axonia.expertise.domain.CommunityStrands.State;
import dev.axonia.expertise.domain.CommunityStrands.Strand;
import dev.axonia.expertise.domain.CommunityStrands.StrandTalks;

import static org.assertj.core.api.Assertions.assertThat;

class StrandWeaverTest {

    private static final Instant MARCH = Instant.parse("2026-03-01T12:00:00Z");
    private static final Instant JUNE = Instant.parse("2026-06-01T12:00:00Z");
    private static final Instant JANUARY = Instant.parse("2027-01-01T12:00:00Z");

    private static final NamedArea DATA = new NamedArea(8, "Data", List.of("kafka", "postgres"));
    private static final NamedArea QUALITY = new NamedArea(3, "Quality", List.of("testing"));

    @SafeVarargs
    private static CommunitySession held(long id, Instant at, Set<String>... talks) {

        return new CommunitySession(id, "Session " + id, at, null, true, true, List.of(talks));
    }

    @SafeVarargs
    private static CommunitySession scheduled(long id, Instant at, Set<String>... talks) {

        return new CommunitySession(id, null, at, null, false, false, List.of(talks));
    }

    private static CommunityStrands weave(List<CommunitySession> sessions, NamedArea... areas) {

        return StrandWeaver.weave(sessions, List.of(areas), Map.of("apache-kafka", "kafka", "k8s", "kubernetes"));
    }

    private static List<Integer> strandPerSession(CommunityStrands strands) {

        return strands.sessions().stream().map(session -> session.talks().getFirst().strand()).toList();
    }

    @Test
    void namedAreasAreTheSubjectsInTheirOwnOrder() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("testing"), Set.of("testing", "junit"))), DATA, QUALITY);

        // then
        assertThat(actual.named()).isTrue();
        assertThat(actual.strands()).containsExactly(new Strand("area:8", "Data", 0, null),
                new Strand("area:3", "Quality", 2, MARCH));
        assertThat(actual.sessions().getFirst().talks()).containsExactly(new StrandTalks(1, 2));
    }

    @Test
    void aTalkRunsThroughTheAreaThatMatchesMostOfItsTags() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("kafka", "postgres", "testing")),
                held(2, MARCH, Set.of("testing", "kafka")), held(3, MARCH, Set.of("css"))), QUALITY, DATA);

        // then: two of three tags, then a tie the order decides, then no match
        assertThat(strandPerSession(actual)).containsExactly(1, 0, 2);
        assertThat(actual.strands().getLast()).isEqualTo(new Strand("rest", "Everything else", 1, MARCH));
    }

    @Test
    void aVariantAndItsCanonicalAreOneTag() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("apache-kafka", "kafka", "testing"))), QUALITY, DATA);

        // then: folded they match once each, so the order decides
        assertThat(strandPerSession(actual)).containsExactly(0);
    }

    @Test
    void anAreaHoldingAVariantTakesTheCanonical() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("kafka"))),
                new NamedArea(1, "Streams", List.of("apache-kafka")));

        // then
        assertThat(strandPerSession(actual)).containsExactly(0);
    }

    @Test
    void withoutAreasTheMostUsedCanonicalTagsOfHeldTalksAreTheSubjects() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("kafka", "ddd"), Set.of("ddd")),
                held(2, JUNE, Set.of("apache-kafka"), Set.of("kafka", "css")),
                scheduled(3, JANUARY, Set.of("css"), Set.of("rust"))));

        // then
        assertThat(actual.named()).isFalse();
        assertThat(actual.strands()).containsExactly(new Strand("tag:kafka", "kafka", 3, JUNE),
                new Strand("tag:ddd", "ddd", 1, MARCH), new Strand("tag:css", "css", 0, null),
                new Strand("rest", "Everything else", 0, null));
        assertThat(actual.sessions().getLast().talks()).containsExactly(new StrandTalks(2, 1), new StrandTalks(3, 1));
    }

    @Test
    void atMostFifteenSubjectsStandBesideTheRest() {

        // given
        var areas = IntStream.rangeClosed(1, 17).mapToObj(i -> new NamedArea(i, "Area " + i, List.of("t" + i, "u" + i)))
                .toArray(NamedArea[]::new);

        // when: the sixteenth area matches most of the first talk, so no shown area may claim it
        var actual = weave(List.of(held(1, MARCH, Set.of("t1", "t16", "u16")), held(2, MARCH, Set.of("t15"))), areas);

        // then
        assertThat(actual.strands()).hasSize(16).last().isEqualTo(new Strand("rest", "Everything else", 1, MARCH));
        assertThat(strandPerSession(actual)).containsExactly(15, 14);
    }

    @Test
    void theRestIsAbsentWhenNothingFallsIntoIt() {

        // when
        var actual = weave(List.of(held(1, MARCH, Set.of("kafka"))), DATA);

        // then
        assertThat(actual.strands()).extracting(Strand::key).containsExactly("area:8");
    }

    @Test
    void aSessionIsHeldAwaitingOrPlanned() {

        // given: closed while it was still running, over without an answer, not over yet
        var closedEarly = new CommunitySession(1, null, MARCH, null, true, false, List.of());
        var unanswered = new CommunitySession(2, null, JUNE, null, false, true, List.of());
        var notOver = new CommunitySession(3, null, JUNE, null, false, false, List.of());

        // when
        var actual = weave(List.of(closedEarly, unanswered, notOver));

        // then
        assertThat(actual.sessions()).extracting(CommunityStrands.ThreadedSession::state).containsExactly(State.HELD,
                State.AWAITING, State.PLANNED);
    }

    @Test
    void theMatchingHoldsTheCanonicalTagsOfEverySubjectAndTheirSpellings() {

        // when
        var actual = weave(List.of(), DATA, new NamedArea(5, "Empty", List.of()), QUALITY,
                new NamedArea(6, "Empty too", List.of()));

        // then
        assertThat(actual.matching())
                .isEqualTo(new Matching(List.of(List.of("kafka", "postgres"), List.of(), List.of("testing"), List.of()),
                        Map.of("apache-kafka", "kafka")));
    }

    @Test
    void theMatchingKeepsTheAreasThatAreNotShown() {

        // given
        var areas = IntStream.rangeClosed(1, 17).mapToObj(i -> new NamedArea(i, "Area " + i, List.of("t" + i)))
                .toArray(NamedArea[]::new);

        // when
        var actual = weave(List.of(), areas);

        // then
        assertThat(actual.strands()).hasSize(15);
        assertThat(actual.matching().subjects()).hasSize(17).last().isEqualTo(List.of("t17"));
    }

    @Test
    void withoutAreasTheMatchingHoldsTheTagsShown() {

        // given
        var tags = IntStream.rangeClosed(10, 29).mapToObj(i -> Set.of("t" + i)).toList();

        // when
        var actual = weave(List.of(new CommunitySession(1, null, MARCH, null, true, true, tags)));

        // then
        assertThat(actual.strands()).hasSize(16);
        assertThat(actual.matching().subjects()).hasSize(15).startsWith(List.of("t10"));
        assertThat(actual.matching().aliases()).isEmpty();
    }

    @Test
    void onlyHeldTalksCountForAStrand() {

        // when
        var actual = weave(List.of(held(1, JUNE, Set.of("kafka")), held(2, MARCH, Set.of("kafka")),
                scheduled(3, JANUARY, Set.of("kafka"))), DATA);

        // then
        assertThat(actual.strands()).containsExactly(new Strand("area:8", "Data", 2, JUNE));
        assertThat(actual.sessions().getLast().talks()).containsExactly(new StrandTalks(0, 1));
    }

    @Test
    void aCommunityThatNeverMetHasNothing() {

        // when
        var actual = weave(List.of());

        // then
        assertThat(actual)
                .isEqualTo(new CommunityStrands(false, List.of(), List.of(), new Matching(List.of(), Map.of())));
    }
}

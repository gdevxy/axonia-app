package dev.axonia.learning.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.axonia.expertise.api.CommunityAreas;
import dev.axonia.learning.api.HeldArea;
import dev.axonia.learning.api.MemberFace;
import dev.axonia.learning.api.WantedArea;

import static org.assertj.core.api.Assertions.assertThat;

class LearningFoldTest {

    private static final Instant EARLY = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant LATE = Instant.parse("2026-06-01T00:00:00Z");

    private final CommunityAreas areas = new CommunityAreas(Map.of("k8s", "kubernetes"));

    @Test
    void heldAreasFoldSpellingsKeepingTheEarliestDateInDateOrder() {

        var held = LearningFold.held(List.of(intent("alice", "kafka", LATE), intent("alice", "kubernetes", LATE),
                intent("alice", "k8s", EARLY)), areas, nobody());

        assertThat(held).containsExactly(new HeldArea("kubernetes", EARLY, 0, List.of()),
                new HeldArea("kafka", LATE, 0, List.of()));
    }

    @Test
    void heldAreasOfOneDateAreInNameOrder() {

        var held = LearningFold.held(List.of(intent("alice", "rust", EARLY), intent("alice", "helm", EARLY)), areas,
                nobody());

        assertThat(held).containsExactly(new HeldArea("helm", EARLY, 0, List.of()),
                new HeldArea("rust", EARLY, 0, List.of()));
    }

    @Test
    void heldAreaCarriesTheOpenPeopleOfItsArea() {

        var lea = new MemberFace("lea", "Lea Moser", null);
        var ben = new MemberFace("ben", "Ben", "ben.png");

        var held = LearningFold.held(List.of(intent("alice", "k8s", EARLY)), areas,
                openOn(Map.of("kubernetes", List.of(lea, ben), "kafka", List.of(new MemberFace("kim", "Kim", null)))));

        assertThat(held).containsExactly(new HeldArea("kubernetes", EARLY, 2, List.of(lea, ben)));
    }

    @Test
    void heldAreaExcludesTheMember() {

        var lea = new MemberFace("lea", "Lea Moser", null);

        var held = LearningFold.held(List.of(intent("alice", "kafka", EARLY)), areas,
                openOn(Map.of("kafka", List.of(new MemberFace("alice", "Alice", null), lea))));

        assertThat(held).containsExactly(new HeldArea("kafka", EARLY, 1, List.of(lea)));
    }

    @Test
    void heldAreaShowsTheFirstFourFacesAndCountsEveryoneElseOpen() {

        var faces = Stream.of("alice", "a", "b", "c", "d", "e").map(id -> new MemberFace(id, id, null)).toList();

        var held = LearningFold.held(List.of(intent("alice", "kafka", EARLY)), areas, openOn(Map.of("kafka", faces)));

        assertThat(held).singleElement().satisfies(area -> {
            assertThat(area.openCount()).isEqualTo(5);
            assertThat(area.open()).extracting(MemberFace::userId).containsExactly("a", "b", "c", "d");
        });
    }

    @Test
    void heldAreaWithNobodyOpenHasAnEmptyList() {

        var held = LearningFold.held(List.of(intent("alice", "rust", EARLY)), areas,
                openOn(Map.of("kafka", List.of(new MemberFace("lea", "Lea Moser", null)))));

        assertThat(held).containsExactly(new HeldArea("rust", EARLY, 0, List.of()));
    }

    @Test
    void learnersOfEveryAreaAreEachMemberOnceTheReaderFirstThenEarliestFirst() {

        var learners = LearningFold.learnersByArea(List.of(intent("bob", "kubernetes", LATE),
                intent("carol", "k8s", LATE), intent("carol", "kubernetes", EARLY), intent("alice", "k8s", LATE),
                intent("bob", "kafka", EARLY)), areas, "alice");

        assertThat(learners).isEqualTo(Map.of("kubernetes", List.of("alice", "carol", "bob"), "kafka", List.of("bob")));
    }

    @Test
    void wantedIsSortedByLearnersThenNameWithZeroSupply() {

        var learners = Map.of("kafka", List.of("alice"), "rust", List.of("bob", "carol"), "helm", List.of("dave"),
                "kubernetes", List.of("alice", "bob"));

        var wanted = LearningFold.wanted(learners, facesOf("alice", "bob", "carol", "dave"),
                new AreaSupply("alice", Map.of(), Map.of("kafka", 3)));

        assertThat(wanted).extracting(WantedArea::tag).containsExactly("kubernetes", "rust", "helm", "kafka");
        assertThat(wanted).extracting(WantedArea::learners).containsExactly(2, 2, 1, 1);
        assertThat(wanted).extracting(WantedArea::canBeAsked).containsExactly(0, 0, 0, 3);
    }

    @Test
    void wantedAreaShowsFourLearnersAndFourOfTheOthersOpen() {

        var five = List.of("a", "b", "c", "d", "e");
        var faces = facesOf("alice", "a", "b", "c", "d", "e");
        var open = Stream.of("alice", "a", "b", "c", "d", "e").map(faces::get).toList();

        var wanted = LearningFold.wanted(Map.of("kafka", five), faces,
                new AreaSupply("alice", Map.of("kafka", open), Map.of("kafka", 6)));

        assertThat(wanted).singleElement().satisfies(area -> {
            assertThat(area.learners()).isEqualTo(5);
            assertThat(area.learnerFaces()).extracting(MemberFace::userId).containsExactly("a", "b", "c", "d");
            assertThat(area.openCount()).isEqualTo(5);
            assertThat(area.open()).extracting(MemberFace::userId).containsExactly("a", "b", "c", "d");
        });
    }

    @Test
    void learnersOfAnAreaAreEachMemberOnceAtTheirEarliestDateEarliestFirst() {

        var learners = LearningFold.learners(List.of(intent("bob", "kubernetes", LATE), intent("alice", "k8s", LATE),
                intent("alice", "kubernetes", EARLY), intent("carol", "kafka", EARLY)), areas, "kubernetes");

        assertThat(learners).containsExactly(Map.entry("alice", EARLY), Map.entry("bob", LATE));
    }

    @Test
    void learnersOfOneDateAreInIdOrder() {

        var learners = LearningFold.learners(List.of(intent("bob", "kafka", EARLY), intent("alice", "kafka", EARLY)),
                areas, "kafka");

        assertThat(learners).containsExactly(Map.entry("alice", EARLY), Map.entry("bob", EARLY));
    }

    private static AreaSupply nobody() {

        return openOn(Map.of());
    }

    private static AreaSupply openOn(Map<String, List<MemberFace>> open) {

        return new AreaSupply("alice", open, Map.of());
    }

    private static Map<String, MemberFace> facesOf(String... ids) {

        return Stream.of(ids).collect(Collectors.toMap(Function.identity(), id -> new MemberFace(id, id, null)));
    }

    private static LearningIntent intent(String user, String tag, Instant at) {

        return LearningIntent.builder().communityId(7L).userId(user).tag(tag).declaredAt(at).build();
    }
}

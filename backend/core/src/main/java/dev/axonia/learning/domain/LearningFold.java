package dev.axonia.learning.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BinaryOperator;

import dev.axonia.expertise.api.CommunityAreas;
import dev.axonia.learning.api.HeldArea;
import dev.axonia.learning.api.MemberFace;
import dev.axonia.learning.api.WantedArea;

/** Reads intents stored as typed through the community's merges: one area per canonical, one member per area. */
public final class LearningFold {

    private static final BinaryOperator<Instant> EARLIER = BinaryOperator.minBy(Comparator.naturalOrder());

    private static final Comparator<Map.Entry<String, Instant>> EARLIEST_FIRST = Map.Entry
            .<String, Instant>comparingByValue().thenComparing(Map.Entry.comparingByKey());

    private LearningFold() {
    }

    /**
     * One member's areas, each at the earliest date they stated any spelling of it, earliest first, with how many
     * people other than the member are open to questions on it and the first of them, in the order given.
     */
    public static List<HeldArea> held(List<LearningIntent> intents, CommunityAreas areas, AreaSupply supply) {

        var firstByArea = new HashMap<String, Instant>();
        for (var intent : intents) {
            firstByArea.merge(areas.canonicalOf(intent.tag()), intent.declaredAt(), EARLIER);
        }
        return firstByArea.entrySet().stream().map(e -> heldArea(e.getKey(), e.getValue(), supply.openTo(e.getKey())))
                .sorted(Comparator.comparing(HeldArea::declaredAt).thenComparing(HeldArea::tag)).toList();
    }

    private static HeldArea heldArea(String area, Instant declaredAt, List<MemberFace> others) {

        return new HeldArea(area, declaredAt, others.size(), firstOf(others));
    }

    /**
     * The learners of every area wanted, each member once however many spellings they typed: the reader first, then the
     * others by the earliest date they stated any spelling of it.
     */
    public static Map<String, List<String>> learnersByArea(List<LearningIntent> intents, CommunityAreas areas,
            String readerId) {

        var firstByArea = new HashMap<String, Map<String, Instant>>();
        for (var intent : intents) {
            firstByArea.computeIfAbsent(areas.canonicalOf(intent.tag()), area -> new HashMap<>()).merge(intent.userId(),
                    intent.declaredAt(), EARLIER);
        }
        var readerFirst = Comparator.comparing((Map.Entry<String, Instant> first) -> !first.getKey().equals(readerId));
        var learners = new HashMap<String, List<String>>();
        firstByArea.forEach((area, firsts) -> learners.put(area, firsts.entrySet().stream()
                .sorted(readerFirst.thenComparing(EARLIEST_FIRST)).map(Map.Entry::getKey).toList()));
        return learners;
    }

    /** Every area wanted with its learners and who can be asked, most wanted first. */
    public static List<WantedArea> wanted(Map<String, List<String>> learnersByArea, Map<String, MemberFace> faces,
            AreaSupply supply) {

        return learnersByArea.entrySet().stream().map(e -> {
            var open = supply.openTo(e.getKey());
            return WantedArea.builder().tag(e.getKey()).learners(e.getValue().size())
                    .learnerFaces(firstOf(e.getValue()).stream().map(faces::get).toList())
                    .canBeAsked(supply.canBeAskedOn(e.getKey())).openCount(open.size()).open(firstOf(open)).build();
        }).sorted(Comparator.comparingInt(WantedArea::learners).reversed().thenComparing(WantedArea::tag)).toList();
    }

    /** As many as a learning row shows. */
    public static <T> List<T> firstOf(List<T> people) {

        return people.stream().limit(HeldArea.MAX_FACES).toList();
    }

    /** Each member's areas as the community reads them, once each, sorted by name. */
    public static Map<String, List<String>> areasByLearner(List<LearningIntent> intents, CommunityAreas areas) {

        var areasByUser = new TreeMap<String, Set<String>>();
        for (var intent : intents) {
            areasByUser.computeIfAbsent(intent.userId(), user -> new TreeSet<>()).add(areas.canonicalOf(intent.tag()));
        }
        var sorted = new LinkedHashMap<String, List<String>>();
        areasByUser.forEach((user, userAreas) -> sorted.put(user, List.copyOf(userAreas)));
        return sorted;
    }

    /** Each member holding the area, at the earliest date they stated any spelling of it, earliest first. */
    public static List<Map.Entry<String, Instant>> learners(List<LearningIntent> intents, CommunityAreas areas,
            String area) {

        var firstByUser = new HashMap<String, Instant>();
        for (var intent : intents) {
            if (areas.canonicalOf(intent.tag()).equals(area)) {
                firstByUser.merge(intent.userId(), intent.declaredAt(), EARLIER);
            }
        }
        return firstByUser.entrySet().stream().map(e -> Map.entry(e.getKey(), e.getValue())).sorted(EARLIEST_FIRST)
                .toList();
    }
}

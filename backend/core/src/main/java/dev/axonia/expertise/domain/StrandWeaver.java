package dev.axonia.expertise.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import dev.axonia.expertise.domain.CommunityStrands.Matching;
import dev.axonia.expertise.domain.CommunityStrands.State;
import dev.axonia.expertise.domain.CommunityStrands.Strand;
import dev.axonia.expertise.domain.CommunityStrands.StrandTalks;
import dev.axonia.expertise.domain.CommunityStrands.ThreadedSession;

/**
 * Puts every talk of a community on exactly one subject: the one that matches most of its tags, the earlier subject on
 * a tie. The subjects are the named areas or, without any, the canonical tags of the held talks, most used first. A
 * talk that matches none, or whose subject comes after the first {@value #MAX_SUBJECTS}, is on the rest.
 */
public final class StrandWeaver {

    static final int MAX_SUBJECTS = 15;
    static final String REST_KEY = "rest";
    static final String REST_NAME = "Everything else";

    private final List<Subject> subjects;
    private final int subjectCount;
    private final Map<String, Integer> subjectOfTag;
    private final Map<String, String> aliasMap;

    private StrandWeaver(List<Subject> subjects, Map<String, Integer> subjectOfTag, Map<String, String> aliasMap) {

        this.subjects = subjects.subList(0, Math.min(MAX_SUBJECTS, subjects.size()));
        this.subjectCount = subjects.size();
        this.subjectOfTag = subjectOfTag;
        this.aliasMap = aliasMap;
    }

    /**
     * @param sessions
     *            earliest first, the order the answer keeps
     */
    public static CommunityStrands weave(List<CommunitySession> sessions, List<NamedArea> namedAreas,
            Map<String, String> aliasMap) {

        var named = !namedAreas.isEmpty();
        var weaver = named ? overAreas(namedAreas, aliasMap) : overTags(sessions, aliasMap);
        return weaver.weave(named, sessions);
    }

    private static StrandWeaver overAreas(List<NamedArea> areas, Map<String, String> aliasMap) {

        var positions = new HashMap<Long, Integer>();
        areas.forEach(area -> positions.put(area.id(), positions.size()));
        var subjectOfTag = new HashMap<String, Integer>();
        NamedAreaOwners.byCanonicalTag(areas, aliasMap)
                .forEach((tag, areaId) -> subjectOfTag.put(tag, positions.get(areaId)));
        return new StrandWeaver(areas.stream().map(area -> new Subject("area:" + area.id(), area.name())).toList(),
                subjectOfTag, aliasMap);
    }

    private static StrandWeaver overTags(List<CommunitySession> sessions, Map<String, String> aliasMap) {

        var uses = new TreeMap<String, Integer>();
        sessions.stream().filter(CommunitySession::held).flatMap(session -> session.talks().stream())
                .flatMap(tags -> canonical(tags, aliasMap).stream()).forEach(tag -> uses.merge(tag, 1, Integer::sum));
        var tags = uses.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())).map(Map.Entry::getKey)
                .limit(MAX_SUBJECTS).toList();
        var subjectOfTag = new HashMap<String, Integer>();
        tags.forEach(tag -> subjectOfTag.put(tag, subjectOfTag.size()));
        return new StrandWeaver(tags.stream().map(tag -> new Subject("tag:" + tag, tag)).toList(), subjectOfTag,
                aliasMap);
    }

    private CommunityStrands weave(boolean named, List<CommunitySession> sessions) {

        var tallies = new ArrayList<Tally>();
        subjects.forEach(subject -> tallies.add(new Tally(subject)));
        var rest = new Tally(new Subject(REST_KEY, REST_NAME));
        tallies.add(rest);

        var threaded = new ArrayList<ThreadedSession>(sessions.size());
        for (var session : sessions) {
            var counts = new TreeMap<Integer, Integer>();
            session.talks().forEach(tags -> counts.merge(strandOf(tags), 1, Integer::sum));
            counts.forEach((strand, count) -> tallies.get(strand).add(session, count));
            threaded.add(new ThreadedSession(session.id(), session.title(), session.at(), session.seriesTimeZone(),
                    State.of(session), counts.entrySet().stream()
                            .map(entry -> new StrandTalks(entry.getKey(), entry.getValue())).toList()));
        }
        var strands = tallies.stream().filter(tally -> tally != rest || tally.touched).map(Tally::toStrand).toList();
        return new CommunityStrands(named, strands, threaded, matching());
    }

    private Matching matching() {

        var tagsOfSubject = new TreeMap<Integer, List<String>>();
        subjectOfTag.keySet().stream().sorted()
                .forEach(tag -> tagsOfSubject.computeIfAbsent(subjectOfTag.get(tag), i -> new ArrayList<>()).add(tag));
        var tags = IntStream.range(0, subjectCount)
                .mapToObj(subject -> List.copyOf(tagsOfSubject.getOrDefault(subject, List.of()))).toList();
        return new Matching(tags,
                aliasMap.entrySet().stream().filter(alias -> subjectOfTag.containsKey(alias.getValue()))
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    private int strandOf(Set<String> tags) {

        var matches = new TreeMap<Integer, Integer>();
        for (var tag : canonical(tags, aliasMap)) {
            var subject = subjectOfTag.get(tag);
            if (subject != null) {
                matches.merge(subject, 1, Integer::sum);
            }
        }
        var best = subjects.size();
        var most = 0;
        for (var match : matches.entrySet()) {
            if (match.getValue() > most) {
                best = match.getKey();
                most = match.getValue();
            }
        }
        return Math.min(best, subjects.size());
    }

    private static Set<String> canonical(Set<String> tags, Map<String, String> aliasMap) {

        return tags.stream().map(tag -> AliasResolver.canonicalOf(tag, aliasMap)).collect(Collectors.toSet());
    }

    private record Subject(String key, String name) {
    }

    private static final class Tally {

        private final Subject subject;
        private boolean touched;
        private int heldTalks;
        private Instant lastAt;

        private Tally(Subject subject) {

            this.subject = subject;
        }

        private void add(CommunitySession session, int talks) {

            touched = true;
            if (session.held()) {
                heldTalks += talks;
                if (lastAt == null || session.at().isAfter(lastAt)) {
                    lastAt = session.at();
                }
            }
        }

        private Strand toStrand() {

            return new Strand(subject.key(), subject.name(), heldTalks, lastAt);
        }
    }
}

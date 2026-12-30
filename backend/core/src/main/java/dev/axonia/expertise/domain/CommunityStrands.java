package dev.axonia.expertise.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * What a community talks about over time: its subjects, and per session how many talks ran through each. {@code named}
 * says whether the community named the subjects itself or they were read from its tags.
 */
public record CommunityStrands(boolean named, List<Strand> strands, List<ThreadedSession> sessions, Matching matching) {

    public CommunityStrands {

        strands = List.copyOf(strands);
        sessions = List.copyOf(sessions);
    }

    /**
     * What it takes to place something else with tags as a talk is placed. {@code subjects} holds the canonical tags of
     * each subject in order: the one at index {@code i} is the strand at {@code i}, and one past the subjects shown is
     * on the rest. {@code aliases} leads from a spelling to its canonical, for the tags of a subject only.
     */
    public record Matching(List<List<String>> subjects, Map<String, String> aliases) {

        public Matching {

            subjects = List.copyOf(subjects);
            aliases = Map.copyOf(aliases);
        }
    }

    /** One subject. {@code talks} and {@code lastAt} count held sessions only; {@code lastAt} is null without one. */
    public record Strand(String key, String name, int talks, Instant lastAt) {
    }

    /** One session, with the subjects it touched only. {@code seriesTimeZone} is null for a one-off. */
    public record ThreadedSession(long id, String title, Instant at, String seriesTimeZone, State state,
            List<StrandTalks> talks) {

        public ThreadedSession {

            talks = List.copyOf(talks);
        }
    }

    /** How many talks of a session ran through the strand at index {@code strand}. */
    public record StrandTalks(int strand, int count) {
    }

    public enum State {
        HELD, AWAITING, PLANNED;

        static State of(CommunitySession session) {

            if (session.held()) {
                return HELD;
            }
            return session.over() ? AWAITING : PLANNED;
        }
    }
}

package dev.axonia.learning.api;

import java.util.List;

import lombok.Builder;

/**
 * An area members want to learn, named as the community reads it: how many want it, and how many people a search for it
 * would list to ask. It shows the first {@link HeldArea#MAX_FACES} of its learners, the reader ahead of everyone else,
 * and of the {@code openCount} other members who are open to questions on it.
 */
@Builder
public record WantedArea(String tag, int learners, List<MemberFace> learnerFaces, int canBeAsked, int openCount,
        List<MemberFace> open) {
}

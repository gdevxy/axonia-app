package dev.axonia.knowledge.api;

import java.time.Instant;
import java.util.List;

/**
 * An artifact stands as somebody's work. {@code contributedAt} is when it reached the library, or the date of the
 * earliest held session it is linked to when that came first.
 */
public record ArtifactContributed(Long artifactId, Long communityId, String contributorUserId, List<String> tags,
        Instant contributedAt) {
}

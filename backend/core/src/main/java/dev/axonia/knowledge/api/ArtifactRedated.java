package dev.axonia.knowledge.api;

import java.time.Instant;

/** The sessions an artifact is linked to changed, or one of them did, so its contribution counts from another date. */
public record ArtifactRedated(Long artifactId, Long communityId, Instant contributedAt) {
}

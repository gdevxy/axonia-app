package dev.axonia.events.api;

import java.time.Instant;
import java.util.List;

/**
 * A topic's subject or speakers changed: every speaker is credited with offering its tags, none means no offer.
 * {@code proposedAt} is when the topic was created, whatever changed since.
 */
public record TopicTagsChanged(Long topicId, Long communityId, List<String> speakerUserIds, List<String> tags,
        Instant proposedAt) {
}

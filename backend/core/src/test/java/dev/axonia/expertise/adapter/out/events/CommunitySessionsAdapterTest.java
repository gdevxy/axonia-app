package dev.axonia.expertise.adapter.out.events;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.axonia.events.api.SessionTalks;
import dev.axonia.expertise.domain.CommunitySession;

import static org.assertj.core.api.Assertions.assertThat;

class CommunitySessionsAdapterTest {

    @Test
    void of() {

        // given
        var at = Instant.parse("2026-03-01T12:00:00Z");
        var sut = new CommunitySessionsAdapter(
                (organizationId, communityId, now) -> List.of(new SessionTalks(communityId, organizationId, now,
                        "Europe/Zurich", true, false, List.of(Set.of("kafka"), Set.of()))));

        // when
        var actual = sut.of("acme", 5L, at);

        // then
        assertThat(actual).containsExactly(
                new CommunitySession(5L, "acme", at, "Europe/Zurich", true, false, List.of(Set.of("kafka"), Set.of())));
    }
}

package dev.axonia.broker.domain;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test for {@link SignedInSession#markCurrent()} - ruling R-1's contract, exercised in isolation because nothing
 * in this task calls it yet. Both halves matter equally here: {@code current} flips to {@code true}, and everything
 * else survives unchanged, so a future edit cannot silently drop a field on the way through.
 */
class SignedInSessionTest {

    @Test
    void markCurrent_flipsCurrentAndCarriesEveryOtherFieldThrough() {

        // given
        var startedAt = Instant.parse("2026-08-01T10:00:00Z");
        var lastSeenAt = Instant.parse("2026-08-29T09:30:00Z");
        var session = SignedInSession.builder().id("session-1").ipAddress("203.0.113.5").startedAt(startedAt)
                .lastSeenAt(lastSeenAt).build();

        // when
        var marked = session.markCurrent();

        // then current flips to true
        assertThat(marked.current()).isTrue();

        // and every other field is carried through unchanged
        assertThat(marked.id()).isEqualTo(session.id());
        assertThat(marked.ipAddress()).isEqualTo(session.ipAddress());
        assertThat(marked.startedAt()).isEqualTo(session.startedAt());
        assertThat(marked.lastSeenAt()).isEqualTo(session.lastSeenAt());
    }
}

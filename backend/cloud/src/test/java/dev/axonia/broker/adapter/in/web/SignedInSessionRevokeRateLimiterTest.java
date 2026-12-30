package dev.axonia.broker.adapter.in.web;

import org.junit.jupiter.api.Test;

import dev.axonia.FakeRateLimitStore;
import dev.axonia.shared.api.ratelimit.RateLimiters;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;

class SignedInSessionRevokeRateLimiterTest {

    private final FakeRateLimitStore store = new FakeRateLimitStore();

    private final SignedInSessionRevokeRateLimiter limiter = new SignedInSessionRevokeRateLimiter(
            new RateLimiters(store, new SimpleMeterRegistry()));

    @Test
    void sixtyRevocationsAMinuteAreAllowedAndTheSixtyFirstIsNot() {

        // given - the measured worst legitimate case is one member clearing a long list of stale sessions by hand
        for (var i = 0; i < 60; i++) {
            assertThat(limiter.allow("203.0.113.7").allowed()).isTrue();
        }

        // then
        var refusal = limiter.allow("203.0.113.7");
        assertThat(refusal.allowed()).isFalse();
        assertThat(refusal.retryAfterSeconds()).isEqualTo(1);
    }

    @Test
    void theBudgetIsPerAddressRatherThanPerCaller() {

        // given - a known cost of the per-client key: a whole office behind one NAT shares this budget
        for (var i = 0; i < 60; i++) {
            limiter.allow("203.0.113.7");
        }

        // then
        assertThat(limiter.allow("203.0.113.7").allowed()).isFalse();
        assertThat(limiter.allow("198.51.100.9").allowed()).isTrue();
        assertThat(store.keys()).containsExactlyInAnyOrder("ratelimit:signed-in-session-revoke:203.0.113.7",
                "ratelimit:signed-in-session-revoke:198.51.100.9");
    }
}

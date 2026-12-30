package dev.axonia.broker.application;

import org.junit.jupiter.api.Test;

import dev.axonia.FakeRateLimitStore;
import dev.axonia.shared.api.ratelimit.RateLimiters;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;

class EmailDomainVerificationRateLimiterTest {

    private final FakeRateLimitStore store = new FakeRateLimitStore();

    private final EmailDomainVerificationRateLimiter limiter = new EmailDomainVerificationRateLimiter(
            new RateLimiters(store, new SimpleMeterRegistry()));

    @Test
    void tenChecksAMinuteAreAllowedAndTheEleventhIsNot() {

        // given - each check resolves a name the caller chose, so an unmetered endpoint is a supply of outbound
        // lookups against nameservers that need never answer
        for (var i = 0; i < 10; i++) {
            assertThat(limiter.allow("acme").allowed()).isTrue();
        }

        // then
        var refusal = limiter.allow("acme");
        assertThat(refusal.allowed()).isFalse();
        assertThat(refusal.retryAfterSeconds()).isEqualTo(6);
    }

    @Test
    void theBudgetBelongsToTheOrganizationRatherThanToOneAdministrator() {

        // given - a tenant with several administrators would otherwise get several budgets for one tenant's abuse
        for (var i = 0; i < 10; i++) {
            limiter.allow("acme");
        }

        // then
        assertThat(limiter.allow("acme").allowed()).isFalse();
        assertThat(limiter.allow("globex").allowed()).isTrue();
        assertThat(store.keys()).containsExactlyInAnyOrder("ratelimit:sso-email-domain-verification:acme",
                "ratelimit:sso-email-domain-verification:globex");
    }
}

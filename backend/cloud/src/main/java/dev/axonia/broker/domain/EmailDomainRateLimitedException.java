package dev.axonia.broker.domain;

import dev.axonia.shared.api.ratelimit.RateLimitDecision;

/**
 * The Organization has spent its domain-verification budget for this window. Carries the wait so the 429 can be honest
 * about it.
 */
public class EmailDomainRateLimitedException extends RuntimeException {

    private final long retryAfterSeconds;

    public EmailDomainRateLimitedException(RateLimitDecision refusal) {

        super("Too many domain checks. Try again shortly.");
        this.retryAfterSeconds = refusal.retryAfterSeconds();
    }

    public long retryAfterSeconds() {

        return retryAfterSeconds;
    }
}

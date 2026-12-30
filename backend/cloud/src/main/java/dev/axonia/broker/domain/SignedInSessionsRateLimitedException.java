package dev.axonia.broker.domain;

import dev.axonia.shared.api.ratelimit.RateLimitDecision;

/**
 * The calling address has spent its session-revocation budget for this window. Carries the wait so the 429 can be
 * honest about it.
 */
public class SignedInSessionsRateLimitedException extends RuntimeException {

    private final long retryAfterSeconds;

    public SignedInSessionsRateLimitedException(RateLimitDecision refusal) {

        super("Too many session changes. Try again shortly.");
        this.retryAfterSeconds = refusal.retryAfterSeconds();
    }

    public long retryAfterSeconds() {

        return retryAfterSeconds;
    }
}

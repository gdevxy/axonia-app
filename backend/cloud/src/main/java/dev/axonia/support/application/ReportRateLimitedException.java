package dev.axonia.support.application;

import dev.axonia.shared.api.ratelimit.RateLimitDecision;

/** The caller has spent their report budget. Carries the wait so the 429 can be honest about it. */
public class ReportRateLimitedException extends RuntimeException {

    private final long retryAfterSeconds;

    public ReportRateLimitedException(RateLimitDecision decision) {

        super("Too many reports from this account in the last hour. Please wait before filing another.");
        this.retryAfterSeconds = decision.retryAfterSeconds();
    }

    public long retryAfterSeconds() {

        return retryAfterSeconds;
    }
}

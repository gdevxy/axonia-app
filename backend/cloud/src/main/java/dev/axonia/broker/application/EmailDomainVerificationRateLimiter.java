package dev.axonia.broker.application;

import java.time.Duration;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.ratelimit.RateLimitDecision;
import dev.axonia.shared.api.ratelimit.RateLimiter;
import dev.axonia.shared.api.ratelimit.RateLimiters;

/**
 * Abuse backstop for domain verification, the one endpoint in this module that makes an outbound network call on
 * demand.
 *
 * <p>
 * A verification resolves a DNS name the caller chose, bounded at a couple of seconds per configured nameserver. That
 * is cheap for the caller and not cheap for the application: enough concurrent lookups against nameservers that never
 * answer occupy request threads for every tenant, not just the caller's. Keyed on the Organization rather than on the
 * user, because the cost is the tenant's to bear and a tenant with several administrators would otherwise get several
 * budgets for the same abuse.
 *
 * <p>
 * It fails open. {@link RateLimiter} allows the call when the shared store cannot be reached, counting and logging the
 * degraded decision instead of refusing; for a budget whose job is to bound a denial of service that is the condition
 * under which it matters most. Deliberate, not overlooked: every limiter in this application behaves that way, and one
 * that failed closed here would turn a Redis outage into "no tenant can prove a domain" on top of the outage. The
 * transaction boundary in {@link EmailDomainProof} is the guard that does not depend on Redis being up.
 *
 * <p>
 * Ten a minute is generous for the real use - an administrator publishes a record and re-checks a handful of times
 * while it propagates - and turns away a script. It sits alongside the twenty-claim cap in {@link EmailDomainClaims},
 * which bounds how many distinct names there are to check in the first place.
 */
@Component
public class EmailDomainVerificationRateLimiter {

    private static final int CHECKS_PER_MINUTE = 10;

    private final RateLimiter limiter;

    public EmailDomainVerificationRateLimiter(RateLimiters rateLimiters) {

        this.limiter = rateLimiters.create("sso-email-domain-verification", CHECKS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /** Whether this Organization may run one more DNS check, and how long to wait when it may not. */
    public RateLimitDecision allow(String organizationId) {

        return limiter.tryConsume(organizationId);
    }
}

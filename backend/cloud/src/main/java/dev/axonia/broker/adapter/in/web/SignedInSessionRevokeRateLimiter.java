package dev.axonia.broker.adapter.in.web;

import java.time.Duration;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.ratelimit.RateLimitDecision;
import dev.axonia.shared.api.ratelimit.RateLimiter;
import dev.axonia.shared.api.ratelimit.RateLimiters;

/**
 * Abuse backstop for the two routes that end a signed-in session, keyed on the calling address. Both routes already
 * require an authenticated JWT ({@code SecurityConfig} maps {@code /axonia/**} to {@code authenticated()}), so there is
 * no anonymous-caller threat this key defends against here; it is keyed this way because the brief mandates it, and
 * because per-client, not per-user, is this application's convention for a rate limit since roadmap 0043 moved every
 * limiter onto a shared, keyed store.
 *
 * <p>
 * Sixty a minute, not a smaller round number: {@code KeycloakSessionsAdapter} records a real, measured user holding 105
 * open sessions at once, and the worst legitimate case is that same member clearing their list one click at a time as
 * fast as they can. Sixty a minute clears any realistic list inside two minutes while still capping a script at roughly
 * a tenth of what an actual flood would need. The key is an address rather than a person, so a whole office behind one
 * NAT shares this one budget - a known cost of the per-client convention every other address-keyed limiter in this
 * application already carries, not an oversight specific to this one.
 */
@Component
public class SignedInSessionRevokeRateLimiter {

    private static final int REVOCATIONS_PER_MINUTE = 60;

    private final RateLimiter limiter;

    public SignedInSessionRevokeRateLimiter(RateLimiters rateLimiters) {

        this.limiter = rateLimiters.create("signed-in-session-revoke", REVOCATIONS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /** Whether the calling address may end one more session, and how long to wait when it may not. */
    public RateLimitDecision allow(String clientAddress) {

        return limiter.tryConsume(clientAddress);
    }
}

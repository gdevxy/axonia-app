package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Duration;

import org.springframework.stereotype.Component;

import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.shared.api.cache.RecentlySeen;

/**
 * Members {@link SuccessionRecorder} has already looked at and found unmatched, so it looks again once a window rather
 * than once a request.
 *
 * <p>
 * Without it the Keycloak admin read the recorder makes, which nothing caches, repeats for every parallel call a page
 * load fires, and goes on repeating for every window of the whole declared succession, because a member who was never
 * matched never gains the row that would stop the ask. That is every genuine new joiner on the arriving connection,
 * which on a migrating customer is most of them.
 *
 * <p>
 * Deliberately a memo of the negative and not of the positive: {@code sso_succession_link} already stops the second ask
 * for everybody who <em>was</em> matched, durably and across instances, which no in-process memory could.
 *
 * <p>
 * A bean of its own rather than a field of the recorder, because the memory measures its window on the application's
 * {@link Clock}, which a field initialiser of the recorder cannot see.
 */
@Component
class UnmatchedArrivals {

    /**
     * The same window {@code UserProvisioningFilter} debounces provisioning over: the recorder runs inside that one.
     */
    static final Duration RECHECK_AFTER = Duration.ofMinutes(10);

    private static final int MAX_REMEMBERED = 10_000;

    private final RecentlySeen seen;

    UnmatchedArrivals(Clock clock) {

        this.seen = new RecentlySeen(RECHECK_AFTER, MAX_REMEMBERED, clock);
    }

    boolean isDue(SsoConnectionRecord arriving, String subject) {

        return seen.isDue(key(arriving, subject));
    }

    void remember(SsoConnectionRecord arriving, String subject) {

        seen.remember(key(arriving, subject));
    }

    private static String key(SsoConnectionRecord arriving, String subject) {

        return arriving.getOrganizationId() + "|" + arriving.getId() + "|" + subject;
    }
}

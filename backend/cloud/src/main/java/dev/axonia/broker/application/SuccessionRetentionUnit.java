package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SsoConnectionRecord;

/**
 * Deletes a succession's match record once matching has been over for the retention period, keeping the number it
 * amounted to on the connection.
 *
 * <p>
 * The anchor is when matching stopped, which is {@code succession_closed_at} for a window somebody ended and
 * {@code succession_closes_at} for one that lapsed on its own. A window still open has neither in the past and is never
 * reached.
 *
 * <p>
 * A bean of its own rather than a private method on {@link SuccessionRetentionSweep}, because the sweep enters the
 * Organization's RLS scope around this call: a self-invocation would go through neither the {@code @Transactional}
 * proxy nor, therefore, a connection carrying {@code app.current_org}.
 *
 * <p>
 * The retention period arrives as a constructor parameter rather than on the field, so that a test can hand it one
 * alongside a fixed {@link Clock}, which is what the rule turns on, and so that exactly one mechanism sets it: a
 * {@code @Value} left on the field as well would have Spring write the same value a second time by reflection, after
 * the constructor had already set it. Four parameters stays under PMD's {@code ExcessiveParameterList} threshold of 5.
 */
@Component
public class SuccessionRetentionUnit {

    private final SsoConnectionStore connections;

    private final SuccessionLinkStore links;

    private final Clock clock;

    private final Duration after;

    public SuccessionRetentionUnit(SsoConnectionStore connections, SuccessionLinkStore links, Clock clock,
            @Value("${axonia.identity.succession-retention.after:90d}") Duration after) {

        this.connections = connections;
        this.links = links;
        this.clock = clock;
        this.after = after;
    }

    /**
     * How many of this Organization's connections this run purged. Never SQL {@code now()}: the cutoff is the injected
     * clock's instant, less the retention period.
     */
    @Transactional
    public int sweep(String organizationId) {

        var purgedBefore = Instant.now(clock).minus(after);
        var purged = 0;
        for (var connection : connections.findByOrganizationId(organizationId)) {
            if (isDue(connection, purgedBefore)) {
                purge(connection);
                purged++;
            }
        }
        return purged;
    }

    /** Already purged is not due again: a second run would overwrite the total with the zero the first one left. */
    private boolean isDue(SsoConnectionRecord connection, Instant purgedBefore) {

        if (connection.getSuccessionMatchedTotal() != null) {
            return false;
        }
        var stopped = connection.getSuccessionClosedAt() == null
                ? connection.getSuccessionClosesAt()
                : connection.getSuccessionClosedAt();
        return stopped != null && stopped.isBefore(purgedBefore);
    }

    private void purge(SsoConnectionRecord connection) {

        var organizationId = connection.getOrganizationId();
        var total = links.countByOrganizationIdAndSsoConnectionId(organizationId, connection.getId());
        links.purgeMatchesOf(organizationId, connection.getId());
        connections.save(connection.toBuilder().successionMatchedTotal(total).build());
    }
}

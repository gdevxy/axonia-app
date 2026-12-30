package dev.axonia.broker.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The eighth tick (ADR-0027): for every active enterprise organization, deletes the match record of every succession
 * whose matching has been over for the retention period, keeping only the number it amounted to.
 * {@link OrganizationIds#ofKind} filtered to {@code "ENTERPRISE"} is the same enterprise-only discovery
 * {@link SsoWatchSweep} uses, because a succession is declared on an SSO connection and those are enterprise-only too.
 *
 * <p>
 * {@link SuccessionRetentionUnit} is a bean of its own rather than a private method here, per ADR-0027: a
 * self-invocation would go through neither the {@code @Transactional} proxy nor a connection carrying
 * {@code app.current_org}, so the delete would run outside the Organization's row-level security scope. Each
 * organization is wrapped in its own try/catch, exactly as {@link SsoWatchSweep} is, so one tenant's failure never
 * aborts the tick for every other tenant. The failure log carries only the organization id and the failing exception's
 * class name, never anything about who was matched.
 *
 * <p>
 * The initial delay is a separate, short {@code axonia.identity.succession-retention.initial-delay} property (default
 * {@code 15m}), independent of the 24-hour {@code axonia.identity.succession-retention.interval}, for the reason
 * {@link SsoWatchSweep} states. Nothing goes wrong quickly when this one is silent - the rows simply stay - but they
 * are personal data being kept past the point they are useful, so the deadman matters and so does reaching the first
 * run.
 *
 * <p>
 * {@code BrokerTasks} runs {@link #tick} once across the cluster (ADR-0009).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SuccessionRetentionSweep {

    private final OrganizationIds organizationIds;
    private final SuccessionRetentionUnit unit;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(BrokerMeters.SUCCESSION_RETENTION, () -> {
            for (var organizationId : organizationIds.ofKind("ENTERPRISE")) {
                try {
                    OrganizationScope.runAs(organizationId, () -> unit.sweep(organizationId));
                } catch (RuntimeException e) {
                    log.warn("Succession retention failed for organization {}: {}", organizationId,
                            e.getClass().getSimpleName());
                }
            }
        });
    }
}

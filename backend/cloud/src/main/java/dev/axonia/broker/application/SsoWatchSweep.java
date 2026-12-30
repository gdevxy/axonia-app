package dev.axonia.broker.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * One of the scheduled ticks whose unit of work is an organization: for every active enterprise organization, asks
 * whether its SAML metadata descriptor URL still answers, and records only that. {@link OrganizationIds#ofKind}
 * filtered to {@code "ENTERPRISE"} narrows it, because an SSO connection is enterprise-only.
 *
 * <p>
 * This is a health signal, not the rotation mechanism: Keycloak refreshes its own certificate cache from the same URL
 * on its own schedule, independently of this tick. A daily cadence is therefore ample. Each organization is wrapped in
 * its own try/catch, exactly as {@code CommunicationSweep} does, so one tenant's unreachable provider or transient
 * network failure never aborts the tick for every other tenant. The failure log carries only the organization id and
 * the failing exception's class name, never anything about the URL or the response.
 *
 * <p>
 * The initial delay is a separate, short {@code axonia.identity.sso-watch.initial-delay} property (default
 * {@code 10m}), independent of the 24-hour {@code axonia.identity.sso-watch.interval}. The clustered scheduler keeps
 * the trigger across restarts, so the delay applies only when the task is first registered or its schedule changes, and
 * a short one means the first watch happens that day rather than the next.
 *
 * <p>
 * {@code BrokerTasks} runs {@link #tick} once across the cluster (ADR-0009).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SsoWatchSweep {

    private final OrganizationIds organizationIds;
    private final SsoWatchUnit unit;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(BrokerMeters.SSO_WATCH, () -> {
            for (var organizationId : organizationIds.ofKind("ENTERPRISE")) {
                try {
                    OrganizationScope.runAs(organizationId, () -> unit.check(organizationId));
                } catch (RuntimeException e) {
                    log.warn("SSO metadata watch failed for organization {}: {}", organizationId,
                            e.getClass().getSimpleName());
                }
            }
        });
    }
}

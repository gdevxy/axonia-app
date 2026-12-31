package dev.axonia.broker.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Settles at Keycloak the email domains that are still due, in the companies that have any. */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailDomainReleaseSweep {

    private final OrganizationIds organizationIds;
    private final EmailDomainRelease release;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(BrokerMeters.EMAIL_DOMAIN_RELEASE, () -> {
            for (var organizationId : organizationIds.ofKind("ENTERPRISE")) {
                try {
                    OrganizationScope.runAs(organizationId, () -> settleWhatIsDue(organizationId));
                } catch (RuntimeException e) {
                    log.warn("Settling the email domains of organization {} failed: {}", organizationId,
                            e.getClass().getSimpleName());
                }
            }
        });
    }

    private void settleWhatIsDue(String organizationId) {

        if (release.isDue(organizationId)) {
            release.settle(organizationId);
        }
    }
}

package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.application.port.out.ClosingOrganizationAdmin;
import dev.axonia.broker.application.port.out.IdentityOrganizationRemovalStore;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * An Organization that exists here is never touched: a removal and the Organization it names are written so that only
 * one of the two is ever committed, and the registry is asked once more before anything goes.
 */
@Component
@RequiredArgsConstructor
public class IdentityOrganizationRemovalService implements IdentityOrganizationRemovals {

    private final IdentityOrganizationRemovalStore removals;
    private final OrganizationRegistry organizations;
    private final ClosingOrganizationAdmin closing;
    private final ClosingAccounts accounts;
    private final IdentityOrganizations identityOrganizations;
    private final Clock clock;

    @Override
    @Transactional
    public void schedule(String organizationId, Duration grace) {
        removals.add(organizationId, clock.instant().plus(grace));
    }

    @Override
    @Transactional
    public boolean withdraw(String organizationId) {
        return removals.removeUnlessBegun(organizationId);
    }

    @Override
    public void carryOut(String organizationId) {

        if (!OrganizationScope.runAs(organizationId, () -> begins(organizationId))) {
            return;
        }
        closing.removeConnections(organizationId);
        closing.managedMembersOf(organizationId).forEach(subject -> accounts.settle(organizationId, subject));
        if (!closing.managedMembersOf(organizationId).isEmpty()) {
            throw new IllegalStateException("Organization " + organizationId
                    + " still has members whose account would go with it at the identity provider");
        }
        identityOrganizations.deleteHubOrganization(organizationId);
        OrganizationScope.runAs(organizationId, () -> removals.remove(organizationId));
    }

    private boolean begins(String organizationId) {
        return !organizations.organizationExists(organizationId) && removals.begin(organizationId, clock.instant());
    }
}

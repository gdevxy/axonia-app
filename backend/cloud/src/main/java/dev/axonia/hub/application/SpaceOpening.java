package dev.axonia.hub.application;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Opens a community or a company at the identity provider and here, or at neither. What the identity provider creates
 * is marked for removal first, and the mark goes in the transaction that founds the Organization. Must not be called
 * inside a transaction.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SpaceOpening {

    private static final Duration LONGEST_OPENING = Duration.ofMinutes(15);

    private final OwnedSpacesLimit limit;
    private final IdentityOrganizationRemovals removals;
    private final IdentityOrganizations identityOrganizations;
    private final SpaceFounding founding;

    /** {@code local} runs under the RLS scope of the new Organization, in the founding transaction. */
    public <T> T open(NewSpace space, Supplier<T> local) {

        limit.requireRoomFor(space.owner());
        var id = space.organizationId();
        OrganizationScope.runAs(id, () -> removals.schedule(id, LONGEST_OPENING));
        try {
            var identityId = identityOrganizations.createFreshHubOrganization(id, space.name());
            return OrganizationScope.runAs(id, () -> founding.found(space, identityId, local));
        } catch (RuntimeException failure) {
            clearUp(id);
            throw failure;
        }
    }

    private void clearUp(String organizationId) {

        try {
            removals.carryOut(organizationId);
        } catch (RuntimeException e) {
            log.warn("Organization {} was not opened and is still to be removed at the identity provider",
                    organizationId, e);
        }
    }

    public record NewSpace(String organizationId, String name, String owner) {
    }
}

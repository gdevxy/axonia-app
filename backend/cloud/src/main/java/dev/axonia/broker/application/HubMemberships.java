package dev.axonia.broker.application;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.identity.api.spi.PastMemberships;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * Whether a person belongs to a hub, decided from their memberships as the identity provider holds them.
 *
 * <p>
 * Each membership's kind is read inside that one Organization's own scope, because the person's own membership already
 * vouches for every id asked about, and a sign-in that names no Organization has no ambient scope to read it in.
 */
@Component
@RequiredArgsConstructor
public class HubMemberships {

    private final OrganizationMembershipSource memberships;
    private final OrganizationRegistry registry;
    private final List<PastMemberships> pastMemberships;

    /**
     * A membership that has ended does not count, although the identity provider may still list it, and neither does
     * one whose Organization is absent from the registry.
     */
    public boolean belongsToAHub(String subject) {

        var past = pastMemberships.stream().flatMap(known -> known.of(subject).stream()).collect(Collectors.toSet());
        return memberships.membershipsFor(subject).stream().map(OrganizationMembership::id)
                .filter(organizationId -> !past.contains(organizationId)).map(this::kindOf).flatMap(Optional::stream)
                .anyMatch(OrganizationKind.HUB::equals);
    }

    private Optional<OrganizationKind> kindOf(String organizationId) {

        return OrganizationScope.runAs(organizationId, () -> registry.organization(organizationId))
                .map(Organization::kind);
    }
}

package dev.axonia.hub.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import lombok.RequiredArgsConstructor;

/**
 * Whether an Organization is a Community Hub, the one question every Hub rule starts from. An Organization the registry
 * does not hold is not one.
 */
@Component
@RequiredArgsConstructor
public class HubKind {

    private final Organizations organizations;

    public boolean isHub(String organizationId) {

        return organizations.byId(organizationId).map(Organization::kind).filter(OrganizationKind.HUB::equals)
                .isPresent();
    }
}

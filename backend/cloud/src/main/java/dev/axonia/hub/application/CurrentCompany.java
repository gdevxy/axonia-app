package dev.axonia.hub.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/** The company the caller stands in. A community is not one, and is answered as if there were none. */
@Component
@RequiredArgsConstructor
class CurrentCompany {

    private final Organizations organizations;

    Organization require() {

        var current = organizations.current();
        if (current.kind() != OrganizationKind.ENTERPRISE) {
            throw new NotFoundException("Company not found");
        }
        return current;
    }
}

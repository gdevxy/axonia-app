package dev.axonia.hub.application;

import org.springframework.stereotype.Service;

import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * Gives the current company another name. Deliberately not transactional: the identity provider is told once the name
 * is saved.
 */
@Service
@RequiredArgsConstructor
public class CompanyRenaming {

    private final CurrentCompany currentCompany;
    private final OrganizationOwners owners;
    private final OrganizationRegistry organizations;
    private final CompanyNameAtIdentityProvider nameAtIdentityProvider;

    public void rename(RenameCompanyRequest request) {

        var company = currentCompany.require().id();
        if (!owners.callerHoldsOwnerRole(company)) {
            throw new ForbiddenException("Only an Owner can rename a company.");
        }
        if (!organizations.renameWhile(OrganizationKind.ENTERPRISE, company, request.name().strip())) {
            throw new NotFoundException("Company not found");
        }
        nameAtIdentityProvider.tell(company);
    }
}

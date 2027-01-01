package dev.axonia.hub.application;

import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.broker.api.CompanyLogins;
import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/**
 * The local half of deleting a company, in one transaction under the caller's own scope. Every condition is asked under
 * the locks that keep it true until the commit, and what the identity provider holds is written down as due with it.
 */
@Component
@RequiredArgsConstructor
class CompanyPurge {

    private final CommunityProvisioning communities;
    private final OrganizationRegistry organizations;
    private final OrganizationOwners owners;
    private final CompanySpaces companySpaces;
    private final CompanyLogins companyLogins;
    private final List<OrganizationDataPurger> purgers;
    private final IdentityOrganizationRemovals removals;

    @Transactional
    public void purge(String company, String typedName) {

        communities.hold(company);
        companyLogins.hold(company);
        var organization = organizations.lockMembership(company);
        if (!owners.callerHoldsOwnerRole(company)) {
            throw new ForbiddenException("Only an Owner can delete a company.");
        }
        if (!organization.name().equals(typedName)) {
            throw new ValidationException("company_name_mismatch", "The name typed is not the name of this company.");
        }
        if (!companySpaces.of(company).openedByPerson()) {
            throw new ConflictException("provisioned_company", "This company is closed by the operator.");
        }
        if (companyLogins.existsIn(company)) {
            throw new ConflictException("company_login_connected", "The company login has to be removed first.");
        }
        purgers.forEach(purger -> purger.purge(company));
        organizations.delete(company, OrganizationKind.ENTERPRISE);
        removals.schedule(company, Duration.ZERO);
    }
}

package dev.axonia.hub.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.CompanyLogins;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Passes on the name a company has by now, once it is saved. The name is only read by whoever operates the identity
 * provider, so a failure is logged and undoes nothing. Connections wait meanwhile, because the identity provider keeps
 * the name and the email domains of a company in one record that every writer replaces. Two renames wait for each other
 * likewise, so the later name is the one that stays.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CompanyNameAtIdentityProvider {

    private final CompanyLogins companyLogins;
    private final OrganizationRegistry organizations;
    private final IdentityOrganizations identityOrganizations;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void tell(String organizationId) {

        companyLogins.hold(organizationId);
        organizations.organization(organizationId).map(Organization::name)
                .ifPresent(name -> tell(organizationId, name));
    }

    private void tell(String organizationId, String name) {

        try {
            identityOrganizations.renameHubOrganization(organizationId, name);
        } catch (RuntimeException ex) {
            log.warn("The identity provider still has the former name of Organization '{}'", organizationId, ex);
        }
    }
}

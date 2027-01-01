package dev.axonia.hub.application;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.IdentityOrganizations;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Passes on the name of a company that was a community. The name is only read by whoever operates the identity
 * provider, so a failure is logged and undoes nothing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CompanyNameAtIdentityProvider {

    private final IdentityOrganizations identityOrganizations;

    public void tell(String organizationId, String name) {

        try {
            identityOrganizations.renameHubOrganization(organizationId, name);
        } catch (RuntimeException ex) {
            log.warn("The identity provider still has the former name of Organization '{}'", organizationId, ex);
        }
    }
}

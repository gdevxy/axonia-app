package dev.axonia.hub.adapter.in.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.CommunityDetailsChanged;
import dev.axonia.hub.application.CompanyNameAtIdentityProvider;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ValidationException;
import lombok.RequiredArgsConstructor;

/**
 * Keeps a hub's outward identity in step with its single community (strict 1:1): when the community's name or
 * description change, the Organization registry card (name + tagline) and the name noted at the Keycloak organization
 * follow.
 *
 * <p>
 * Deliberately a plain synchronous {@link EventListener} — NOT {@code @ApplicationModuleListener} — so it joins the
 * community-rename transaction: the registry update commits atomically with the community row, and a Keycloak failure
 * rolls the whole edit back. Keycloak is told first, because writing the registry row holds up everybody who joins.
 * Should the hub turn out to be a company by then, the community's edit stands and the company keeps its own name.
 */
@Component
@RequiredArgsConstructor
class HubCardSyncListener {

    private final OrganizationRegistry organizationService;
    private final HubRegistry hubRegistry;
    private final IdentityOrganizations identityOrganizations;
    private final CompanyNameAtIdentityProvider companyName;
    private final ApplicationEventPublisher events;

    @EventListener
    void on(CommunityDetailsChanged event) {

        var organization = organizationService.organization(event.organizationId());
        if (organization.isEmpty() || organization.get().kind() != OrganizationKind.HUB) {
            return;
        }
        if (event.name().length() > CreateHubRequest.NAME_MAX_LENGTH) {
            throw new ValidationException("HUB_NAME_TOO_LONG",
                    "A community's name is limited to %d characters".formatted(CreateHubRequest.NAME_MAX_LENGTH));
        }
        identityOrganizations.renameHubOrganization(event.organizationId(), event.name());
        if (!hubRegistry.updateCard(event.organizationId(), event.name(), tagline(event.description()))) {
            organizationService.organization(event.organizationId())
                    .map(company -> new CompanyNameOvertaken(company.id(), company.name()))
                    .ifPresent(events::publishEvent);
        }
    }

    /** Once the edit is committed, so that nothing waits for the identity provider. */
    @TransactionalEventListener
    void on(CompanyNameOvertaken event) {

        companyName.tell(event.organizationId(), event.companyName());
    }

    /** The card tagline is a preview of the community's description, cut to the card's column limit. */
    private static String tagline(String description) {

        if (description == null || description.length() <= CreateHubRequest.TAGLINE_MAX_LENGTH) {
            return description;
        }
        return description.substring(0, CreateHubRequest.TAGLINE_MAX_LENGTH);
    }
}

package dev.axonia.hub.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.CommunityDetailsChanged;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ValidationException;
import lombok.RequiredArgsConstructor;

/**
 * Keeps a hub's outward identity in step with its single community (strict 1:1): when the community's name or
 * description change, the Organization registry card (name + tagline) and the Keycloak organization's display name
 * follow.
 *
 * <p>
 * Deliberately a plain synchronous {@link EventListener} — NOT {@code @ApplicationModuleListener} — so it joins the
 * community-rename transaction: the registry update commits atomically with the community row, and a Keycloak failure
 * rolls the whole edit back. The pair can never diverge, matching the create path where identity confirms before local
 * state exists.
 */
@Component
@RequiredArgsConstructor
class HubCardSyncListener {

    private final OrganizationRegistry organizationService;
    private final HubRegistry hubRegistry;
    private final IdentityOrganizations identityOrganizations;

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
        hubRegistry.updateCard(event.organizationId(), event.name(), tagline(event.description()));
        identityOrganizations.renameHubOrganization(event.organizationId(), event.name());
    }

    /** The card tagline is a preview of the community's description, cut to the card's column limit. */
    private static String tagline(String description) {

        if (description == null || description.length() <= CreateHubRequest.TAGLINE_MAX_LENGTH) {
            return description;
        }
        return description.substring(0, CreateHubRequest.TAGLINE_MAX_LENGTH);
    }
}

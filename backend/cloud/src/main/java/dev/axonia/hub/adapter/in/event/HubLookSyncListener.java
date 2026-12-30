package dev.axonia.hub.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.community.api.CommunityLookChanged;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * Keeps a hub's public-card look & feel in step with its single community (strict 1:1): when the community's badge or
 * accent color change, the hub's card follows. Synchronous {@link EventListener} on purpose - it joins the look & feel
 * transaction so card and community can never diverge (same stance as HubCardSyncListener).
 */
@Component
@RequiredArgsConstructor
class HubLookSyncListener {

    private final OrganizationRegistry organizationService;
    private final HubRegistry hubRegistry;

    @EventListener
    void on(CommunityLookChanged event) {
        var organization = organizationService.organization(event.organizationId());
        if (organization.isEmpty() || organization.get().kind() != OrganizationKind.HUB) {
            return;
        }
        hubRegistry.updateLook(event.organizationId(), event.badgeKey(), event.accentColor());
    }
}

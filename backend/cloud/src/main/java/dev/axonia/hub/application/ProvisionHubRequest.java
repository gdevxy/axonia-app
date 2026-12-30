package dev.axonia.hub.application;

import dev.axonia.hub.domain.HubVisibility;
import lombok.Builder;

/** Everything the atomic DB half of hub creation needs: the hub's registry row plus its creator's binding. */
@Builder
public record ProvisionHubRequest(String organizationId, String name, HubVisibility visibility, String tagline,
        String publicAddress, String creatorSubject, String creatorLabel) {
}

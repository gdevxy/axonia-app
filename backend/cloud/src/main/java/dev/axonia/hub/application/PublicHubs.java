package dev.axonia.hub.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * The anonymous public-hub directory: what anybody may see of a hub that chose to be listed. An anonymous read sets no
 * Organization, so row visibility comes solely from the public-hub RLS policies behind {@link HubCards}.
 */
@Service
@RequiredArgsConstructor
public class PublicHubs {

    private final HubCards hubCards;
    private final MediaLinks mediaLinks;

    @Transactional(readOnly = true)
    public List<PublicHubSummary> directory(String query) {

        return hubCards.publicCards(query).stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public PublicHubSummary preview(String address) {

        return toSummary(hubCards.publicCardByAddress(address)
                .orElseThrow(() -> new NotFoundException("Hub not found: " + address)));
    }

    private PublicHubSummary toSummary(HubCard hub) {

        var badgeUrl = hub.badgeKey() == null ? null : mediaLinks.urlFor(hub.badgeKey());
        return new PublicHubSummary(hub.id(), hub.publicAddress(), hub.name(), hub.tagline(), hub.memberCount(),
                badgeUrl, hub.accentColor());
    }
}

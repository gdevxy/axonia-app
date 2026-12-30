package dev.axonia.hub.adapter.out.identity;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * Decorates Org-switcher rows with a hub card's look & feel, and resolves each row's kind.
 *
 * <p>
 * {@link #lookFor} reads go through the hub cards' ambient RLS SELECT policies: public hubs resolve from any scope, the
 * active hub resolves for its own members, anything else - an enterprise Organization included, which has no card - is
 * absent and the switcher falls back to initials.
 *
 * <p>
 * {@link #kindFor} does not: kind is coarse, non-sensitive taxonomy, and the caller's own Keycloak membership (the only
 * ids ever passed in here) already vouches for every id — so each lookup briefly assumes that one organization's own
 * RLS scope ({@link OrganizationScope#runAs}) to read just its kind, the same pattern {@code HubService.acceptInvite}
 * uses to resolve a hub the caller has not joined yet. Only badge and accent colour stay gated to the ambient scope;
 * kind does not inherit that gate.
 */
@Component
@RequiredArgsConstructor
class RegistryCardLookSource implements OrganizationCardLookSource {

    private final OrganizationRegistry organizationService;
    private final HubCards hubCards;
    private final MediaLinks mediaLinks;

    @Override
    @Transactional(readOnly = true)
    public Map<String, CardLook> lookFor(Collection<String> organizationIds) {
        return hubCards.cards(organizationIds).stream().collect(Collectors.toMap(HubCard::id, this::toLook));
    }

    @Override
    public Map<String, String> kindFor(Collection<String> organizationIds) {
        return organizationIds.stream().map(this::kindEntry).flatMap(Optional::stream)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private CardLook toLook(HubCard card) {
        var badgeUrl = card.badgeKey() == null ? null : mediaLinks.urlFor(card.badgeKey());
        return new CardLook(badgeUrl, card.accentColor());
    }

    private Optional<Map.Entry<String, String>> kindEntry(String organizationId) {
        return OrganizationScope.runAs(organizationId, () -> organizationService.organization(organizationId))
                .map(organization -> Map.entry(organizationId, organization.kind().name()));
    }
}

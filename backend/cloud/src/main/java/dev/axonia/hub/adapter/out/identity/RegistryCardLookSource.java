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
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * Decorates Org-switcher rows with a hub card's look & feel, and resolves each row's name and kind.
 *
 * <p>
 * {@link #lookFor} reads go through the hub cards' ambient RLS SELECT policies: public hubs resolve from any scope, the
 * active hub resolves for its own members, anything else - an enterprise Organization included, which has no card - is
 * absent and the switcher falls back to initials.
 *
 * <p>
 * {@link #registered} does not: the caller's own Keycloak membership (the only ids ever passed in here) already vouches
 * for every id, so each lookup briefly assumes that one organization's own RLS scope ({@link OrganizationScope#runAs})
 * to read just its name and kind.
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
    public Map<String, RegisteredOrganization> registered(Collection<String> organizationIds) {
        return organizationIds.stream().map(this::organization).flatMap(Optional::stream)
                .collect(Collectors.toMap(Organization::id,
                        organization -> new RegisteredOrganization(organization.name(), organization.kind().name())));
    }

    private CardLook toLook(HubCard card) {
        var badgeUrl = card.badgeKey() == null ? null : mediaLinks.urlFor(card.badgeKey());
        return new CardLook(badgeUrl, card.accentColor());
    }

    private Optional<Organization> organization(String organizationId) {
        return OrganizationScope.runAs(organizationId, () -> organizationService.organization(organizationId));
    }
}

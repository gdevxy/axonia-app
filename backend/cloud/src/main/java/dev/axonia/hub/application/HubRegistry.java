package dev.axonia.hub.application;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistration;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * Writes a hub's registry row and its card together. Every write joins the caller's transaction and must run under the
 * hub's own RLS scope (see {@code dev.axonia.shared.api.tenancy.OrganizationScope}); the address checks read public
 * cards only, which their public-directory policy exposes to any scope.
 */
@Component
@RequiredArgsConstructor
public class HubRegistry {

    private final OrganizationRegistry organizationService;
    private final HubCards hubCards;
    private final Clock clock;

    /** Registers a hub: its Organization, of the hub kind, and its card, counting its creator as its first member. */
    @Transactional
    public HubCard register(HubRegistration registration) {
        organizationService.register(OrganizationRegistration.builder().id(registration.id()).name(registration.name())
                .kind(OrganizationKind.HUB).build());
        var card = HubCard.builder().id(registration.id()).name(registration.name())
                .visibility(registration.visibility()).tagline(registration.tagline())
                .publicAddress(registration.publicAddress()).memberCount(1L).build();
        hubCards.add(card);
        return card;
    }

    /** True when a public hub already claims this vanity address. */
    @Transactional(readOnly = true)
    public boolean publicAddressTaken(String address) {
        return hubCards.publicAddressTaken(address);
    }

    /** {@code base} if free, otherwise the first free {@code base-2}, {@code base-3}, ... */
    @Transactional(readOnly = true)
    public String nextFreePublicAddress(String base) {
        var candidate = base;
        var counter = 1;
        while (hubCards.publicAddressTaken(candidate)) {
            counter++;
            candidate = base + "-" + counter;
        }
        return candidate;
    }

    /**
     * Updates a hub's public card facts - display name and tagline. Joins the caller's transaction so the card can
     * never diverge from the community rename that triggered it. False, with nothing written, when the Organization is
     * a company by now: its name is its own.
     */
    @Transactional
    public boolean updateCard(String id, String name, String tagline) {
        if (!organizationService.renameWhile(OrganizationKind.HUB, id, name)) {
            return false;
        }
        hubCards.updateTagline(id, tagline);
        return true;
    }

    /** Syncs a hub's card look and feel - badge storage key and accent color. A company has no card to sync. */
    @Transactional
    public void updateLook(String id, String badgeKey, String accentColor) {
        hubCards.updateLook(id, badgeKey, accentColor, clock.instant());
    }

    /** Takes the hub's card, and the address with it, and makes its Organization a company of this name. */
    @Transactional
    public void becomeCompany(String id, String name) {
        hubCards.remove(id);
        organizationService.convert(id, OrganizationKind.HUB, OrganizationKind.ENTERPRISE, name);
    }

    @Transactional
    public void incrementMemberCount(String id) {
        hubCards.incrementMemberCount(id, clock.instant());
    }

    @Transactional
    public void decrementMemberCount(String id) {
        hubCards.decrementMemberCount(id, clock.instant());
    }

    /**
     * Removes a hub's registry row, and its card with it - the final local step of hub deletion. The caller has already
     * purged every other organization-scoped row in the same transaction.
     */
    @Transactional
    public void delete(String id) {
        organizationService.delete(id, OrganizationKind.HUB);
    }
}

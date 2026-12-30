package dev.axonia.hub.domain;

import lombok.Builder;

/**
 * A Community Hub's card: its Organization's id and name, and what the hub's own {@code hub_card} row holds about it.
 * {@code visibility} governs whether the hub is listed in the public directory and instantly joinable; {@code tagline}
 * is its short directory blurb; {@code memberCount} is the member tally shown in the directory and bumped atomically on
 * join; {@code badgeKey} is the storage key of the hub community's badge, {@code accentColor} its {@code #rrggbb}
 * accent, and {@code publicAddress} its vanity URL slug - all nullable, synced from the community's look and feel.
 */
@Builder
public record HubCard(String id, String name, HubVisibility visibility, String tagline, long memberCount,
        String badgeKey, String accentColor, String publicAddress) {
}

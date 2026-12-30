package dev.axonia.hub.application;

/** A public hub's Discover-card metadata - the only fields anonymous callers ever see. */
public record PublicHubSummary(String id, String address, String name, String tagline, long memberCount,
        String badgeUrl, String accentColor) {
}

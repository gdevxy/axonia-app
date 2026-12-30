package dev.axonia.hub.application;

/**
 * A community's outward face behind a valid invite code: the same card facts the public preview shows, plus who
 * invited. For a private hub this is the sanctioned reveal — reachable only through a live code.
 */
public record InvitePreview(String id, String address, String name, String tagline, long memberCount, String badgeUrl,
        String accentColor, String inviterName) {
}

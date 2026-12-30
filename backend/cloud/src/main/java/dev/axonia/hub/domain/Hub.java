package dev.axonia.hub.domain;

/**
 * A Community Hub as the API exposes it. {@code id} is the opaque tenant identifier used by every authenticated
 * endpoint; {@code address} is the public vanity slug (only present for public hubs, {@code null} for private).
 */
public record Hub(String id, String address, String name, HubVisibility visibility, String tagline, long memberCount) {

    public static Hub from(HubCard card) {
        return new Hub(card.id(), card.publicAddress(), card.name(), card.visibility(), card.tagline(),
                card.memberCount());
    }
}

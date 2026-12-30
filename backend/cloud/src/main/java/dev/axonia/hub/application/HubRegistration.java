package dev.axonia.hub.application;

import dev.axonia.hub.domain.HubVisibility;
import lombok.Builder;

/**
 * The facts needed to register a Community Hub: opaque id, display name, visibility, tagline, and the public vanity
 * address (null for a private hub).
 */
@Builder
public record HubRegistration(String id, String name, HubVisibility visibility, String tagline, String publicAddress) {
}

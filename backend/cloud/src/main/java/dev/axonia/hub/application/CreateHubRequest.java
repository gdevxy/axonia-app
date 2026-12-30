package dev.axonia.hub.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import dev.axonia.hub.domain.HubVisibility;

public record CreateHubRequest(@NotBlank @Size(max = CreateHubRequest.NAME_MAX_LENGTH) String name,
        @Size(max = CreateHubRequest.TAGLINE_MAX_LENGTH) String tagline, @NotNull HubVisibility visibility) {

    /** Card-fact limits, mirrored by the organization registry columns (V16: name 120, tagline 160). */
    public static final int NAME_MAX_LENGTH = 80;
    public static final int TAGLINE_MAX_LENGTH = 160;
}

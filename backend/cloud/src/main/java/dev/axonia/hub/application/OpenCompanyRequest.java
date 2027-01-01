package dev.axonia.hub.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OpenCompanyRequest(@NotBlank @Size(max = OpenCompanyRequest.NAME_MAX_LENGTH) String name,
        @NotBlank @Size(max = OpenCompanyRequest.NAME_MAX_LENGTH) String communityName) {

    static final int NAME_MAX_LENGTH = 80;
}

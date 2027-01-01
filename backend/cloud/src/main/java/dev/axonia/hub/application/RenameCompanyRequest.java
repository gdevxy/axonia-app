package dev.axonia.hub.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameCompanyRequest(@NotBlank @Size(max = OpenCompanyRequest.NAME_MAX_LENGTH) String name) {
}

package dev.axonia.hub.application;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The name of the company, the members the Owner had before them when they decided, and those of them who do not come
 * along.
 */
public record ConversionRequest(@NotBlank @Size(max = OpenCompanyRequest.NAME_MAX_LENGTH) String companyName,
        @NotNull Set<@NotNull String> seen, @NotNull Set<@NotNull String> removed) {
}

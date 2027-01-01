package dev.axonia.organization.domain;

import dev.axonia.organization.api.OrganizationKind;

/** An Organization of kind {@code from} that becomes one of kind {@code to}, under the name it has as such. */
public record KindChange(OrganizationKind from, OrganizationKind to, String name) {
}

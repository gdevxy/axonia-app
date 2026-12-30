package dev.axonia.organization.domain;

import java.time.Instant;

import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import lombok.Builder;

/**
 * One Organization's registry row as the registry holds it, every column included.
 */
@Builder
public record RegistryEntry(String id, String name, OrganizationKind kind, OrganizationLifecycleState lifecycleState,
        Instant closedAt, String closedBy, boolean communicationsEnabled, Instant createdAt, Instant updatedAt) {
}

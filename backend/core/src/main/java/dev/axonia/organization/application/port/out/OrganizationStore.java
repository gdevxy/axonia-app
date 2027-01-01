package dev.axonia.organization.application.port.out;

import java.time.Instant;
import java.util.Optional;

import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistration;
import dev.axonia.organization.domain.KindChange;
import dev.axonia.organization.domain.RegistryEntry;

/** Where the Organization registry keeps its rows. */
public interface OrganizationStore {

    /** Inserts a fresh registry row: active, communications on. */
    RegistryEntry register(OrganizationRegistration registration);

    boolean exists(String id);

    Optional<RegistryEntry> find(String id);

    /** Locks the row until the surrounding transaction ends, without blocking inserts that reference it. */
    Optional<RegistryEntry> lock(String id);

    /** Holds off the deletion of the row, and nothing else, until the surrounding transaction ends. */
    Optional<RegistryEntry> keep(String id);

    /** Writes the name alone. Returns the affected row count, {@code 0} for an unknown id. */
    int rename(String id, String name, Instant updatedAt);

    /** Writes the name of an Organization that is of {@code kind}. Returns the affected row count. */
    int renameWhile(OrganizationKind kind, String id, String name, Instant updatedAt);

    /** Writes the kind and the name together. Returns the affected row count, {@code 0} unless the kind was as said. */
    int convert(String id, KindChange change, Instant updatedAt);

    /**
     * Flips the organization-wide kill switch for outbound member messaging, stamping {@code updatedAt}. Returns the
     * affected row count, {@code 0} for an unknown id.
     */
    int setCommunicationsEnabled(String id, boolean enabled, Instant updatedAt);

    void delete(String id);
}

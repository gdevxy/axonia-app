package dev.axonia.organization.api;

import java.util.Optional;

/**
 * The Organization registry as other modules drive it: existence, lookup and naming. There is deliberately no
 * auto-vivifying "ensure" operation: {@link #register} writes only the registry row, and its caller assembles the rest
 * of the provisioning transaction.
 */
public interface OrganizationRegistry {

    /**
     * Registers an Organization's registry row. Callers must already be executing under an RLS scope for
     * {@code registration.id()} (see {@code dev.axonia.shared.api.tenancy.OrganizationScope}).
     */
    Organization register(OrganizationRegistration registration);

    boolean organizationExists(String id);

    /** Looks up an Organization registry row by id, fully mapped; empty when absent. */
    Optional<Organization> organization(String id);

    /**
     * Holds the Organization until the caller's transaction ends and returns it as it stands now. Whatever changes who
     * belongs to an Organization takes this first and reads the rest afterwards, so two such changes never overlap.
     * Rows that only reference the Organization can still be inserted meanwhile.
     */
    Organization lockMembership(String organizationId);

    /** The same for a caller with an answer of its own for an Organization that is gone: empty then. */
    Optional<Organization> lockMembershipIfPresent(String organizationId);

    /**
     * Holds off the deletion of the Organization, and nothing else, until the caller's transaction ends: for a step
     * that waits for somebody else's answer. Empty when it is gone.
     */
    Optional<Organization> keepFromDeletion(String organizationId);

    /** Renames an Organization, joining the caller's transaction. The row must exist. */
    void rename(String id, String name);

    /**
     * The same for a caller whose name counts only while the Organization is of {@code kind}: false, and nothing
     * written, when it is of another kind by now.
     */
    boolean renameWhile(OrganizationKind kind, String id, String name);

    /**
     * Turns an Organization of kind {@code from} into one of kind {@code to} under a name of its own. Its id, and so
     * everything that refers to it, stays. The caller holds {@link #lockMembership} and knows that it is of kind
     * {@code from}.
     */
    void convert(String id, OrganizationKind from, OrganizationKind to, String name);

    /** Removes an Organization's registry row, refusing one of another kind than {@code kind}. */
    void delete(String id, OrganizationKind kind);
}

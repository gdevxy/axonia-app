package dev.axonia.broker.application.port.out;

/**
 * The lock one Organization's identity-provider routing is written under, held until the transaction ends.
 *
 * <p>
 * Every broker write plans its routes from the Organization's rows and then rewrites the Organization's domain list in
 * Keycloak by read-modify-write. Since Keycloak 26.8 that list also says which provider each domain routes to, so two
 * writes on one Organization interleaving would each send back a list the other had not seen, and the later one would
 * silently unbind the domain the earlier one had just routed. Taken when the write is planned, and held through the
 * Keycloak calls that follow, so the second write plans only once the first has committed.
 */
public interface OrganizationRoutingLock {

    void lock(String organizationId);
}

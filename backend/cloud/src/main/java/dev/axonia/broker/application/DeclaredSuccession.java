package dev.axonia.broker.application;

import java.time.Instant;

import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecord;

/**
 * What a connection's row says about the succession it is under, in the two values a broker write carries.
 *
 * <p>
 * The predecessor is resolved from the row's own {@code succeeds_connection_id} and from nothing else. That is not
 * tidiness: the Keycloak authenticator trusts {@code axonia.succeeds} and has no way to check that the connection it
 * names belongs to the same customer, because {@code RealmConnections.byAlias} is realm-wide and organization-blind. An
 * alias reaching the provider configuration from a request field would therefore be an account-takeover primitive. The
 * lookup is organization-scoped for the same reason.
 *
 * @param predecessorConnectionId
 *            the row this method resolved, or null when it resolved none. Carried alongside the alias so that a caller
 *            needing the predecessor's <em>other</em> aliases - one identity provider per routable domain, so the base
 *            alias is only ever one of them - can read them off {@code sso_connection_domain} without resolving the
 *            predecessor a second way. That second way is what this record exists to prevent.
 * @param predecessorBaseAlias
 *            the base alias of the connection this one succeeds, or null when it succeeds nothing
 * @param until
 *            when the window shuts, or null for the same reason. Provisioning writes the keys only when both are
 *            present, and verification asserts their absence otherwise, so the two ends agree about a half-declared
 *            succession without either having to decide what one would mean.
 */
public record DeclaredSuccession(Long predecessorConnectionId, String predecessorBaseAlias, Instant until) {

    static DeclaredSuccession none() {
        return new DeclaredSuccession(null, null, null);
    }

    /**
     * Whether the relaxation is running at this instant, in the same three terms {@code SuccessionMatch#isOpen} judges
     * a provider by: a predecessor is named, an end is named, and that end has not arrived. Both ends of the feature
     * have to agree about that, because the sign-in door reads it off the provider configuration and never asks this
     * database anything - so a door reading the row states it once, here, rather than each door deciding for itself.
     */
    public boolean isOpenAt(Instant now) {

        return predecessorBaseAlias != null && until != null && now.isBefore(until);
    }

    /**
     * A window an administrator ended early is shut, whatever its end date said, so it declares nothing. A predecessor
     * the Organization no longer has declares nothing either: it is unreachable while the succession's foreign key
     * stands, and answering with an alias read from somewhere else would be worse than answering with none.
     *
     * <p>
     * A connection that names itself declares nothing, and that refusal belongs here rather than only at the write that
     * records the column. Every path that reaches Keycloak passes through this method, so a self-succession cannot be
     * provisioned even if the write-time rule is later weakened or bypassed - and a provider told to look for a
     * returning member on its own aliases would match live members of the connection itself on an address alone, which
     * is the one thing the clause about already holding a federated identity exists to prevent.
     */
    public static DeclaredSuccession on(SsoConnectionRecord connection, String organizationId,
            SsoConnectionStore repository) {

        if (connection.getSucceedsConnectionId() == null || connection.getSuccessionClosedAt() != null) {
            return none();
        }
        return repository.findByOrganizationIdAndId(organizationId, connection.getSucceedsConnectionId())
                .filter(predecessor -> !predecessor.getId().equals(connection.getId()))
                .map(predecessor -> new DeclaredSuccession(predecessor.getId(), predecessor.getKeycloakIdpAlias(),
                        connection.getSuccessionClosesAt()))
                .orElseGet(DeclaredSuccession::none);
    }
}

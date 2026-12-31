package dev.axonia.keycloak.assertion;

import java.util.Objects;

import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OrganizationDomainModel;
import org.keycloak.models.OrganizationModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.services.validation.Validation;

/**
 * Whether an address sits on a proven domain of the Organization its identity provider belongs to.
 *
 * <p>
 * Proven is read as routed: axonia binds a domain to a provider only once its Organization has proved it, and never
 * binds the placeholder an Organization without one carries. A domain proved in its DNS zone is the Organization's own,
 * which axonia marks as verified, and covers every connection of it. One a directory vouched for covers the connection
 * it is routed to.
 */
final class ProvenDomains {

    private ProvenDomains() {
    }

    static boolean cover(KeycloakSession session, IdentityProviderModel provider, String address) {

        var organizations = session.getProvider(OrganizationProvider.class);
        if (organizations == null || address == null || !Validation.isEmailValid(address)) {
            return false;
        }
        var domain = address.substring(address.lastIndexOf('@') + 1);
        return provider.getOrganizationIds().stream().map(organizations::getById).filter(Objects::nonNull)
                .flatMap(OrganizationModel::getDomains)
                .filter(held -> domain.equalsIgnoreCase(held.getName()) && held.isAutoRedirect())
                .anyMatch(held -> covers(session, provider, held));
    }

    private static boolean covers(KeycloakSession session, IdentityProviderModel provider,
            OrganizationDomainModel held) {

        var routedTo = held.getIdentityProviderAlias();
        return routedTo != null && (held.isVerified() || Connections.share(session, provider, routedTo));
    }
}

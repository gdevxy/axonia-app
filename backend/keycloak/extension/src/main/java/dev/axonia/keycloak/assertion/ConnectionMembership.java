package dev.axonia.keycloak.assertion;

import java.util.Objects;

import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OrganizationModel;
import org.keycloak.models.UserModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.organization.utils.Organizations;
import org.keycloak.representations.idm.MembershipType;

/**
 * Joins a connection's Organization once an account gets the address it arrived without, on the terms Keycloak's own
 * {@code idp-add-organization-member} applies to a first sign-in. Keycloak keeps no departures, there or here: axonia
 * does, and refuses somebody whose membership ended whatever Keycloak lists.
 */
final class ConnectionMembership {

    private ConnectionMembership() {
    }

    static void join(KeycloakSession session, UserModel user, IdentityProviderModel provider) {

        var organizations = session.getProvider(OrganizationProvider.class);
        if (!user.isEmailVerified()) {
            return;
        }
        var domain = Organizations.getEmailDomain(user.getEmail());
        provider.getOrganizationIds().stream().map(organizations::getById).filter(Objects::nonNull)
                .filter(OrganizationModel::isEnabled)
                .filter(organization -> Organizations.getMatchingDomain(domain, organization) != null)
                .forEach(organization -> join(organizations, organization, user, provider));
    }

    private static void join(OrganizationProvider organizations, OrganizationModel organization, UserModel user,
            IdentityProviderModel provider) {

        var link = organizations.getIdentityProviderLink(organization, provider);
        if (link == null || !link.isAutoMembership() || organization.isMember(user)) {
            return;
        }
        if (link.getMembershipType() == MembershipType.MANAGED) {
            organizations.addManagedMember(organization, user);
        } else {
            organizations.addMember(organization, user);
        }
    }
}

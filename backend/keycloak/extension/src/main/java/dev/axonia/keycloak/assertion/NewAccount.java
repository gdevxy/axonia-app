package dev.axonia.keycloak.assertion;

import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OrganizationModel.OrganizationMemberJoinEvent;
import org.keycloak.models.UserModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.provider.ProviderEvent;

/**
 * An account a connection made and that never joined an Organization, so that nothing in axonia can belong to it. It
 * carries a stamp from its first sign-in until it joins one. An account without the stamp says nothing about its past.
 */
final class NewAccount {

    static final String ATTRIBUTE = "axonia.never-joined-an-organization";

    private NewAccount() {
    }

    static void stamp(KeycloakSession session, UserModel account) {

        if (session.getProvider(OrganizationProvider.class).getByMember(account).findAny().isEmpty()) {
            account.setSingleAttribute(ATTRIBUTE, "true");
        }
    }

    static void onEvent(ProviderEvent event) {

        if (event instanceof OrganizationMemberJoinEvent joined) {
            joined.getUser().removeAttribute(ATTRIBUTE);
        }
    }

    static boolean is(UserModel account) {
        return account.getFirstAttribute(ATTRIBUTE) != null;
    }
}

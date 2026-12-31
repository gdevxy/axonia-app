package dev.axonia.keycloak.assertion;

import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserManager;
import org.keycloak.models.UserModel;
import org.keycloak.services.validation.Validation;

/**
 * The account somebody got from a connection before its domain was proven, when another account holds their address.
 *
 * <p>
 * Once the address counts, an account with nothing on it gives its place up: it is removed, Keycloak treats the arrival
 * as a first sign-in, and the holder of the other account confirms the link or it is not made. Only a
 * {@link NewAccount} is removed. One with another way in or a decision of an administrator on it is left as it is.
 */
final class EarlierAccount {

    private EarlierAccount() {
    }

    static void giveWay(KeycloakSession session, RealmModel realm, BrokeredIdentityContext context) {

        var address = context.getEmail();
        if (address == null) {
            return;
        }
        var provider = context.getIdpConfig();
        var account = session.users().getUserByFederatedIdentity(realm,
                new FederatedIdentityModel(provider.getAlias(), context.getId(), context.getUsername()));
        if (account == null || !Validation.isBlank(account.getEmail())
                || session.users().getUserByEmail(realm, address) == null) {
            return;
        }
        if (isBlank(account) && isReachedOnlyThrough(session, realm, account, provider)) {
            new UserManager(session).removeUser(realm, account);
        } else {
            KeptApart.record(context);
        }
    }

    private static boolean isReachedOnlyThrough(KeycloakSession session, RealmModel realm, UserModel account,
            IdentityProviderModel provider) {

        return session.users().getFederatedIdentitiesStream(realm, account)
                .allMatch(link -> Connections.share(session, provider, link.getIdentityProvider()));
    }

    private static boolean isBlank(UserModel account) {

        return account.isEnabled() && NewAccount.is(account)
                && account.credentialManager().getStoredCredentialsStream().findAny().isEmpty();
    }
}

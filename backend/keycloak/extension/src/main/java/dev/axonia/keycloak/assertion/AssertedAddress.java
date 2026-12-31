package dev.axonia.keycloak.assertion;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.stream.Stream;

import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.jose.jws.crypto.HashUtils;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.credential.PasswordCredentialModel;
import org.keycloak.services.validation.Validation;

/** An account holds the address its connection asserts when it counts; the link is named after it either way. */
final class AssertedAddress {

    private static final String ASSERTED_BEFORE = "axonia.asserted-before";

    private AssertedAddress() {
    }

    /**
     * Before anything the connection asserted is read: a sign-in name that looks like an address is not one. The name
     * the link has now is kept with the arrival, because Keycloak may rename it before the account is updated.
     */
    static void nameTheLink(KeycloakSession session, RealmModel realm, BrokeredIdentityContext context) {

        var alias = context.getIdpConfig().getAlias();
        var user = session.users().getUserByFederatedIdentity(realm,
                new FederatedIdentityModel(alias, context.getId(), context.getUsername()));
        if (user != null) {
            context.getContextData().put(ASSERTED_BEFORE,
                    session.users().getFederatedIdentity(realm, user, alias).getUserName());
        }

        if (context.getUsername() == null || context.getUsername().indexOf('@') >= 0) {
            context.setUsername(ownName(context));
        }
    }

    /**
     * Keycloak recognises an account by a username that is an address too, so without one it gets a name of its own.
     */
    static void settle(KeycloakSession session, BrokeredIdentityContext context) {

        var address = context.getEmail();
        if (Validation.isEmailValid(address)) {
            context.setUsername(address);
        }
        if (ProvenDomains.cover(session, context.getIdpConfig(), address)) {
            context.setModelUsername(address);
        } else {
            context.setEmail(null);
            context.setModelUsername(ownName(context));
        }
    }

    /** Whether the account now holds an address it did not hold before; one from anywhere else is kept. */
    static boolean store(KeycloakSession session, RealmModel realm, UserModel user, BrokeredIdentityContext context) {

        var address = context.getEmail();
        if (address == null || address.equalsIgnoreCase(user.getEmail())
                || session.users().getUserByEmail(realm, address) != null
                || !isMissingOrSupplied(session, realm, user, context)) {
            return false;
        }
        user.setEmail(address);
        user.setEmailVerified(Boolean.TRUE.equals(context.getIdpConfig().isTrustEmail()));
        return true;
    }

    /** Keycloak writes the link's name once; this keeps it the address the connection asserted last. */
    static void renameLink(KeycloakSession session, RealmModel realm, UserModel user, BrokeredIdentityContext context) {

        var link = session.users().getFederatedIdentity(realm, user, context.getIdpConfig().getAlias());
        if (link != null && !Objects.equals(link.getUserName(), context.getUsername())) {
            session.users().updateFederatedIdentity(realm, user, new FederatedIdentityModel(link.getIdentityProvider(),
                    link.getUserId(), context.getUsername(), link.getToken()));
        }
    }

    /**
     * The connection supplied the address when it asserted that same one, may assert it still, and is the only way into
     * the account.
     */
    private static boolean isMissingOrSupplied(KeycloakSession session, RealmModel realm, UserModel user,
            BrokeredIdentityContext context) {

        var held = user.getEmail();
        if (Validation.isBlank(held)) {
            return true;
        }
        var provider = context.getIdpConfig();
        var links = session.users().getFederatedIdentitiesStream(realm, user).toList();
        return ProvenDomains.cover(session, provider, held)
                && Stream
                        .concat(Stream.of(context.getContextData().getOrDefault(ASSERTED_BEFORE, "")),
                                links.stream().map(FederatedIdentityModel::getUserName))
                        .anyMatch(name -> held.equalsIgnoreCase((String) name))
                && links.stream().allMatch(link -> Connections.continues(session, provider, link.getIdentityProvider()))
                && !user.credentialManager().isConfiguredFor(PasswordCredentialModel.TYPE);
    }

    private static String ownName(BrokeredIdentityContext context) {

        return context.getIdpConfig().getAlias() + "."
                + HashUtils.sha256UrlEncodedHash(context.getId(), StandardCharsets.UTF_8);
    }
}

package dev.axonia.keycloak.assertion;

import java.util.HashMap;
import java.util.Set;

import org.keycloak.broker.provider.AbstractIdentityProvider;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.IdentityProviderMapperSyncMode;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

/**
 * What a connection's address and groups become, for OIDC and SAML alike. Other providers keep Keycloak's behaviour.
 *
 * <p>
 * The provider settles both on every sign-in, whichever importers the connection carries. An importer adds what the
 * assertion says to the arrival, which is settled again, and leaves an account that exists to {@link #update}.
 */
final class ConnectionImport {

    private static final String IMPORTED_ATTRIBUTE = "user.attribute";
    private static final Set<String> SETTLED = Set.of(UserModel.EMAIL, UserModel.USERNAME, AssertedGroups.ATTRIBUTE);

    private ConnectionImport() {
    }

    /** Before the importers run and Keycloak looks for the account. */
    static void begin(KeycloakSession session, RealmModel realm, BrokeredIdentityContext context) {

        LinkingOnRequest.refuse(context);
        var provider = context.getIdpConfig();
        if (!Connections.include(provider)) {
            return;
        }
        session.identityProviders().getMappersByAliasStream(provider.getAlias())
                .filter(ConnectionImport::writesOnItsOwn).toList()
                .forEach(importer -> leaveTheAccountToTheProvider(session, importer));
        context.removeUserAttribute(AssertedGroups.ATTRIBUTE);
        AssertedAddress.nameTheLink(session, realm, context);
        settle(session, realm, context);
    }

    /** One importer's part of the arrival. */
    static void add(KeycloakSession session, String attribute, BrokeredIdentityContext context, Runnable keycloak) {

        if (!Connections.include(context.getIdpConfig())) {
            keycloak.run();
            return;
        }
        var groups = AssertedGroups.ATTRIBUTE.equals(attribute);
        if (groups) {
            context.removeUserAttribute(AssertedGroups.ATTRIBUTE);
        }
        keycloak.run();
        if (groups) {
            AssertedGroups.tag(context);
        }
        settle(session, session.getContext().getRealm(), context);
    }

    private static void settle(KeycloakSession session, RealmModel realm, BrokeredIdentityContext context) {

        AssertedAddress.settle(session, context);
        EarlierAccount.giveWay(session, realm, context);
    }

    /** Whether the provider, and not Keycloak, decides about the address of an account that exists. */
    static boolean decidesTheAddress(BrokeredIdentityContext context) {

        var signingIn = context.getAuthenticationSession();
        return Connections.include(context.getIdpConfig()) && (signingIn == null
                || !Boolean.parseBoolean(signingIn.getAuthNote(AbstractIdentityProvider.BROKER_REGISTERED_NEW_USER)));
    }

    static void created(KeycloakSession session, UserModel user, BrokeredIdentityContext context) {

        if (Connections.include(context.getIdpConfig())) {
            NewAccount.stamp(session, user);
        }
    }

    static void updateAddress(KeycloakSession session, RealmModel realm, UserModel user,
            BrokeredIdentityContext context) {

        var held = user.getEmail();
        if (AssertedAddress.store(session, realm, user, context) && held == null) {
            ConnectionMembership.join(session, user, context.getIdpConfig());
        }
    }

    static void update(KeycloakSession session, RealmModel realm, UserModel user, BrokeredIdentityContext context) {

        if (Connections.include(context.getIdpConfig())) {
            AssertedAddress.renameLink(session, realm, user, context);
            AssertedGroups.store(session, user, context);
        }
    }

    private static boolean writesOnItsOwn(IdentityProviderMapperModel importer) {

        return importer.getSyncMode() != IdentityProviderMapperSyncMode.IMPORT
                && SETTLED.contains(importer.getConfig().getOrDefault(IMPORTED_ATTRIBUTE, ""));
    }

    /** On a copy, because Keycloak shares the one it hands out between requests. */
    private static void leaveTheAccountToTheProvider(KeycloakSession session, IdentityProviderMapperModel outdated) {

        var importer = new IdentityProviderMapperModel();
        importer.setId(outdated.getId());
        importer.setName(outdated.getName());
        importer.setIdentityProviderAlias(outdated.getIdentityProviderAlias());
        importer.setIdentityProviderMapper(outdated.getIdentityProviderMapper());
        importer.setConfig(new HashMap<>(outdated.getConfig()));
        importer.setSyncMode(IdentityProviderMapperSyncMode.IMPORT);
        session.identityProviders().updateMapper(importer);
    }
}

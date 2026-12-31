package dev.axonia.keycloak.assertion;

import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;

import dev.axonia.keycloak.linking.SiblingAliases;
import dev.axonia.keycloak.linking.SuccessionMatch;

/** Which identity providers are an Organization's own connection, as opposed to the realm's social providers. */
final class Connections {

    private Connections() {
    }

    static boolean include(IdentityProviderModel provider) {
        return connectionOf(provider) != null || provider.hasOrganization();
    }

    /** Whether {@code alias} is a provider of the same connection as {@code provider}, itself included. */
    static boolean share(KeycloakSession session, IdentityProviderModel provider, String alias) {

        if (alias.equals(provider.getAlias())) {
            return true;
        }
        var connection = connectionOf(provider);
        var other = session.identityProviders().getByAlias(alias);
        return connection != null && other != null && connection.equals(connectionOf(other));
    }

    /** Whether {@code alias} is a provider of the same connection, or of the one it was declared to succeed. */
    static boolean continues(KeycloakSession session, IdentityProviderModel provider, String alias) {

        if (share(session, provider, alias)) {
            return true;
        }
        var predecessor = SuccessionMatch.predecessorOf(provider.getConfig());
        var other = session.identityProviders().getByAlias(alias);
        return predecessor != null && other != null && predecessor.equals(connectionOf(other));
    }

    private static String connectionOf(IdentityProviderModel provider) {
        return provider.getConfig().get(SiblingAliases.CONNECTION_CONFIG_KEY);
    }
}

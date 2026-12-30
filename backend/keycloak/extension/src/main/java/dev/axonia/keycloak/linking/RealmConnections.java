package dev.axonia.keycloak.linking;

import java.util.LinkedHashMap;
import java.util.Map;

import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderQuery;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;

/**
 * Which axonia SSO connection each identity provider in the realm belongs to.
 *
 * <p>
 * The one Keycloak-shaped step both linking authenticators need before they can reason about connections at all, so it
 * is stated once: {@link SiblingAliases} and {@link SuccessionMatch} then work on the plain map it returns.
 */
final class RealmConnections {

    private RealmConnections() {
    }

    /**
     * Every identity provider in the realm that names a connection, as alias to connection.
     *
     * <p>
     * Enumerated through {@code session.identityProviders().getAllStream(IdentityProviderQuery)}: on the 26.7.3 SPI
     * both {@link RealmModel#getIdentityProvidersStream()} and the no-arg
     * {@code IdentityProviderStorageProvider.getAllStream()} are {@code @Deprecated}, and
     * {@link IdentityProviderQuery#any()} is the unfiltered query that this overload requires - narrowing to
     * {@code IdentityProviderQuery.userAuthentication()} would silently drop any future non-authentication provider
     * type from consideration, which the config-key check below does not need.
     *
     * <p>
     * A provider with no connection key is left out rather than mapped to null, which is what lets the callers be plain
     * map lookups with no null handling of their own.
     */
    static Map<String, String> byAlias(KeycloakSession session) {

        var byAlias = new LinkedHashMap<String, String>();
        session.identityProviders().getAllStream(IdentityProviderQuery.any()).forEach(provider -> {
            var connection = connectionOf(provider);
            if (connection != null) {
                byAlias.put(provider.getAlias(), connection);
            }
        });
        return byAlias;
    }

    private static String connectionOf(IdentityProviderModel provider) {

        var config = provider.getConfig();
        return config == null ? null : config.get(SiblingAliases.CONNECTION_CONFIG_KEY);
    }
}

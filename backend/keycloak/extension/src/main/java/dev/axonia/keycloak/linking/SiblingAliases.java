package dev.axonia.keycloak.linking;

import java.util.List;
import java.util.Map;

/**
 * Which other identity-provider aliases belong to the same axonia SSO connection as the one a member just arrived
 * through.
 *
 * <p>
 * Roadmap 0035 provisions one Keycloak identity provider per routable email domain. All of a connection's providers
 * point at the same customer identity provider, but Keycloak records a brokered link per alias, so a company rename
 * moves a member onto a second alias where nothing recognises them. This is the first half of recognising them anyway:
 * the set of aliases worth asking about.
 *
 * <p>
 * The connection is read from an identity-provider config key the axonia backend writes
 * ({@code KeycloakIdentityBrokerAdapter.completeConfig}), never derived from the alias string. Alias derivation
 * ({@code SsoAliases}) exists to prevent collisions, not to be parsed, and re-deriving it here would make a naming rule
 * load-bearing for identity linking across a process boundary where neither side's build could see it drift.
 *
 * <p>
 * Pure by design: everything Keycloak-shaped lives in {@link SiblingLinkAuthenticator}, so this can be read and tested
 * as a plain statement about configuration.
 */
public final class SiblingAliases {

    /** The identity-provider config key naming the connection a provider belongs to. */
    public static final String CONNECTION_CONFIG_KEY = "axonia.connection";

    private SiblingAliases() {
    }

    /**
     * The other aliases of {@code arrivingAlias}'s connection, in the iteration order of {@code connectionByAlias}.
     *
     * @param arrivingAlias
     *            the alias the member signed in through
     * @param connectionByAlias
     *            every identity-provider alias in the realm mapped to its {@link #CONNECTION_CONFIG_KEY} value; an
     *            alias carrying no such value must be absent from the map
     * @return the sibling aliases, never containing {@code arrivingAlias}, and empty when the arriving provider names
     *         no connection - which is every realm-level social broker
     */
    public static List<String> of(String arrivingAlias, Map<String, String> connectionByAlias) {

        var connection = connectionByAlias.get(arrivingAlias);
        if (connection == null || connection.isBlank()) {
            return List.of();
        }
        return connectionByAlias.entrySet().stream()
                .filter(entry -> connection.equals(entry.getValue()) && !arrivingAlias.equals(entry.getKey()))
                .map(Map.Entry::getKey).toList();
    }
}

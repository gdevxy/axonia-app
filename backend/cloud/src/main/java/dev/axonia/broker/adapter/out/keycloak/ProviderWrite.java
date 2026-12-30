package dev.axonia.broker.adapter.out.keycloak;

import java.util.LinkedHashMap;
import java.util.List;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.domain.SsoAliases;

/**
 * One identity provider a broker upsert writes: the alias, and the email domain it routes - or no domain at all, for
 * the base-alias provider of a connection with nothing routable.
 *
 * <p>
 * Distinct from {@link BrokerRoute}, which by construction always names a domain, precisely so that the unrouted case
 * stays expressible here and nowhere else. A route is something the customer asked for; this is something the adapter
 * writes, and the two only coincide while a connection has at least one verified domain.
 *
 * @param alias
 *            the Keycloak identity provider alias to create or update
 * @param domain
 *            the email domain the provider routes, or null when it routes none
 * @param succeededDomain
 *            which of the predecessor connection's domains this provider's addresses came from, or null when they did
 *            not change - which is the case for every provider outside a succession, and for the unrouted base-alias
 *            provider, which has no route to carry the rewrite
 */
record ProviderWrite(String alias, String domain, String succeededDomain) {

    /**
     * Every provider a connection should carry: one per route, or the bare base alias when it has none.
     *
     * <p>
     * One provider per alias, not per route. Two routes sharing an alias would be existence-checked once and then
     * written twice. {@link SsoAliases#forDomain} keeps distinct domains apart everywhere the derived alias fits inside
     * its length cap, and collapses them only where a domain of nearly the maximum length truncates the base alias away
     * - so the pair is rare rather than impossible, and this turns it into one provider, written once, that the
     * Organization routes both domains to.
     */
    static List<ProviderWrite> plannedFor(String baseAlias, List<BrokerRoute> routes) {
        if (routes.isEmpty()) {
            return List.of(new ProviderWrite(baseAlias, null, null));
        }
        var byAlias = new LinkedHashMap<String, ProviderWrite>();
        for (var route : routes) {
            byAlias.putIfAbsent(route.alias(),
                    new ProviderWrite(route.alias(), route.domain(), route.succeededDomain()));
        }
        return byAlias.values().stream().toList();
    }

    boolean isRouted() {
        return domain != null;
    }
}

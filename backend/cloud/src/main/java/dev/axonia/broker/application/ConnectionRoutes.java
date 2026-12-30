package dev.axonia.broker.application;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import lombok.Builder;

/**
 * Decides which Keycloak identity provider alias serves each of a connection's routable domains.
 *
 * <p>
 * A connection's base alias - the one {@link SsoAliases#forNewConnection} minted at creation - already carries
 * {@code federated_identity} rows for whichever domain first authenticated through it. That domain's alias must never
 * change, so {@link #assign} only ever hands the base alias to a domain that already holds it, or, failing that, to the
 * connection's first domain when the connection has no routes recorded yet at all. Every other domain, including the
 * first domain of a connection whose original domain was later dropped, gets a fresh alias derived from the base alias
 * via {@link SsoAliases#forDomain}. The base alias is a one-time grant, not a rotating slot: once it has gone to a
 * domain, or once any domain already has a route, no later domain can claim it.
 *
 * <p>
 * Every alias {@link #assign} produces is a pure function of one domain plus the connection's own organization id and
 * base alias - never of {@code routableDomains}' order or membership as a whole - so the same domain derives the same
 * alias on every future call. Nothing here tracks which aliases a call has already handed out:
 * {@link SsoAliases#forDomain} keeps distinct domains on distinct aliases for every domain short enough for the derived
 * alias to fit its length cap, and the one case that escapes that - two near-maximum-length domains sharing a long
 * prefix - is collapsed to a single provider downstream by {@code ProviderWrite.plannedFor} rather than written twice.
 */
public final class ConnectionRoutes {

    private ConnectionRoutes() {
    }

    public static List<BrokerRoute> assign(ConnectionRoutesRequest request) {

        // DB's UNIQUE(domain) on sso_connection_domain (see V86) makes a duplicated domain in `existing`
        // unreachable, so no merge function is needed here.
        var aliasByDomain = request.existing().stream().collect(Collectors.toMap(
                row -> EmailDomainClaims.normalised(row.getDomain()), SsoConnectionDomainRecord::getKeycloakIdpAlias));

        var baseAliasAvailable = request.existing().isEmpty();
        var routes = new ArrayList<BrokerRoute>();

        // LinkedHashSet: a domain repeated within one call must resolve to one route, not two, while still
        // walking the remaining domains in the order the caller gave them.
        for (var domain : new LinkedHashSet<>(request.routableDomains())) {
            var alias = resolveAlias(request, aliasByDomain, domain, baseAliasAvailable);
            baseAliasAvailable = baseAliasAvailable && !alias.equals(request.baseAlias());
            routes.add(new BrokerRoute(domain, alias));
        }

        return routes;
    }

    private static String resolveAlias(ConnectionRoutesRequest request, Map<String, String> aliasByDomain,
            String domain, boolean baseAliasAvailable) {

        var existingAlias = aliasByDomain.get(domain);
        if (existingAlias != null) {
            return existingAlias;
        }
        return baseAliasAvailable
                ? request.baseAlias()
                : SsoAliases.forDomain(request.organizationId(), request.baseAlias(), domain);
    }

    @Builder
    public record ConnectionRoutesRequest(String organizationId, String baseAlias, List<String> routableDomains,
            List<SsoConnectionDomainRecord> existing) {
    }
}

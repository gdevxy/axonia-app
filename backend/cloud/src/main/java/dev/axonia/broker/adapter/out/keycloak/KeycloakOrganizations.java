package dev.axonia.broker.adapter.out.keycloak;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.OrganizationRouting;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.DomainSettlement;
import dev.axonia.broker.domain.OrganizationDomain;
import lombok.extern.slf4j.Slf4j;

/**
 * The Keycloak Organizations half of broker provisioning: locating or creating an Organization, linking an identity
 * provider to it, and routing its email domains to those providers.
 *
 * <p>
 * Separated from {@link KeycloakIdentityBrokerAdapter} because the two halves fail in unrelated ways and are best read
 * apart: the adapter owns identity providers and their attribute mappers, this class owns organizations and the link
 * between them.
 *
 * <p>
 * Roadmap 0072's upgrade to 26.7.3 exercised the organization routes this class calls against the new image:
 * {@code SsoBrokerIntegrationTest} drives a real Keycloak and the full gate ran green in both suite orders, and
 * organization create, read, update, delete, alias lookup and member add were additionally probed by hand against a
 * live 26.7.3 under the narrowed service-account grant. The individual rejection semantics measured below - which
 * malformed bodies Keycloak refuses, and how - were NOT re-tested, so they keep the version they were measured on:
 * renaming a measurement nobody re-ran is a claim nobody checked.
 *
 * <p>
 * Keycloak 26.8.0 moved routing onto the Organization's domains, and what that changed was measured against the source
 * and a live 26.8.0 on 2026-10-06: a domain bound to a provider not linked to the Organization is refused with a 400,
 * an Organization update overwrites every held domain's binding from the body, and a link written by
 * {@code POST .../identity-providers} is {@code UNMANAGED} until {@code PUT .../identity-providers/{alias}} says
 * otherwise. {@code MultiDomainRoutingIntegrationTest} drives the overwrite against the image and
 * {@code SsoBrokerIntegrationTest} the managed link; the 400 is what {@link #route} running last avoids, and no test
 * provokes it.
 */
@Slf4j
class KeycloakOrganizations {

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakOrganizations(RestClient restClient, KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    /**
     * Returns the Keycloak Organization id for the Organization, creating the org if it does not yet exist.
     *
     * <p>
     * Matching is on {@code alias}, because that is what Keycloak enforces uniqueness on. Matching on {@code name}
     * misses an organization that carries another name than {@link #nameOf} gives, as one created earlier does, and the
     * create that follows is then rejected with {@code 409 A organization with the same alias already exists}.
     *
     * <p>
     * The lookup is {@link #findByAlias}, an exact alias query. If it finds nothing the org is created. An existing
     * Organization's domains are left alone here and brought in line by {@link #route}, which has to run after the
     * providers it binds are linked.
     */
    String ensure(String organizationId, List<String> organizationDomains) {
        return findByAlias(restClient, props.realm(), organizationId).map(org -> (String) org.get("id"))
                .orElseGet(() -> create(organizationId, organizationDomains));
    }

    /**
     * Finds the Organization carrying this exact alias, or empty.
     *
     * <p>
     * The query is {@code ?q=alias:<alias>}, Keycloak's attribute-style exact search. {@code ?search=} must not be used
     * here: it matches an organization's <strong>name</strong> and <strong>domains</strong>, never its alias. That
     * distinction was invisible for the life of the feature because everything axonia created had either
     * {@code name == alias} or a synthetic {@code <alias>.hub.invalid} domain, so a search for the alias matched by
     * accident. An enterprise-provisioned organization has neither - {@code name} is the display name
     * ({@code Zeta Industries}) and its domains are the customer's real ones - so the search returned nothing and the
     * alias filter below never saw the row.
     *
     * <p>
     * Match semantics verified live against Keycloak 26.3 and 26.6, in a realm holding aliases {@code acme},
     * {@code acme-two} and {@code zeta} (name {@code Zeta Industries}): {@code q=alias:acme} returns only {@code acme},
     * {@code q=alias:acm} returns nothing, and {@code search=zeta} returns nothing. The exact query is therefore
     * neither a prefix nor a substring match.
     *
     * <p>
     * The alias filter over the response is kept regardless, as a backstop: no lookup that widens - a future Keycloak,
     * a proxy rewriting the query - may ever produce a match on the wrong organization.
     */
    static Optional<Map<String, Object>> findByAlias(RestClient restClient, String realm, String alias) {
        var found = restClient.get().uri("/admin/realms/{realm}/organizations?q=alias:{alias}", realm, alias).retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        return found == null
                ? Optional.empty()
                : found.stream().filter(org -> alias.equals(org.get("alias"))).findFirst();
    }

    /**
     * The name an Organization has at Keycloak. Keycloak allows each name once in a realm, while Organizations here may
     * share theirs, so it is built from the id. The prefix keeps it apart from the names people typed, which
     * Organizations created earlier still carry.
     */
    static String nameOf(String organizationId) {
        return "organization:" + organizationId;
    }

    private String create(String organizationId, List<String> organizationDomains) {
        var domains = organizationDomains.stream().map(d -> Map.of("name", d)).toList();
        var body = Map.of("name", nameOf(organizationId), "alias", organizationId, "domains", domains);

        var response = restClient.post().uri("/admin/realms/{realm}/organizations", props.realm())
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();

        var location = response.getHeaders().getLocation();
        if (location == null) {
            throw new IllegalStateException("Keycloak did not return a Location header after organization creation");
        }
        var path = location.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * Brings the Organization's domains, and the identity provider each one routes to, in line with one connection's
     * write. What that write may decide is {@link OrganizationRouting}'s to say; this writes it.
     *
     * <p>
     * The domain list is replaced wholesale with what the caller supplies, never merged. An Organization's domain list
     * is shared state across every connection it has, so the caller passes the union of every connection's domains; a
     * merge with what Keycloak already holds could only ever add, and a domain a customer removed could never leave.
     * Dropping a domain from the list is how it stops routing, and Keycloak clears its binding along with it.
     *
     * <p>
     * Runs after the connection's providers are written and linked, never before: Keycloak 26.8 refuses to bind a
     * domain to a provider not linked to the Organization, answering
     * {@code 400 Identity provider '<alias>' is not associated with organization <name>}. Every field of a domain the
     * write does not decide is carried across as Keycloak reported it, because a domain sent without its binding is a
     * domain unbound: Keycloak overwrites a held domain's binding and redirect with whatever the body says.
     *
     * <p>
     * The update is a read-modify-write of the whole representation, not a {@code domains}-only PUT. Verified live
     * against Keycloak 26.6: a body carrying only {@code domains} is rejected with
     * {@code 409 A organization with the same name already exists}, because the omitted {@code name} and {@code alias}
     * are not treated as "leave unchanged". Re-sending the fetched representation with only {@code domains} swapped
     * returns 204 and leaves the organization's identity-provider links intact.
     *
     * <p>
     * Enterprise provisioning creates the Organization ahead of any connection and seeds it with a synthetic
     * {@code <slug>.hub.invalid} domain, because no real domain is known yet. The first connection write replaces it,
     * which is what gives home-domain discovery a real domain to match.
     */
    void route(String orgId, OrganizationRouting routing) {
        rewriteDomains(orgId, routing::applyTo);
    }

    /** See {@link dev.axonia.broker.application.port.out.IdentityBrokerAdmin#settle}. */
    void settle(String organizationId, DomainSettlement settlement) {

        findByAlias(restClient, props.realm(), organizationId).map(org -> (String) org.get("id")).ifPresent(orgId -> {
            var providers = providersOf(orgId);
            var servable = settlement.servedBy(
                    providers.stream().map(provider -> (String) provider.get("alias")).collect(Collectors.toSet()));
            rewriteDomains(orgId, held -> {
                settlement.unclaimedAmong(held).forEach(domain -> log.warn(
                        "Organization {} holds {} at Keycloak without a claim, and keeps it", organizationId, domain));
                return servable.applyTo(organizationId, held);
            });
            leftovers(providers, settlement).forEach(this::remove);
        });
    }

    private static List<String> leftovers(List<Map<String, Object>> providers, DomainSettlement settlement) {

        return providers.stream()
                .filter(provider -> provider.get("config") instanceof Map<?, ?> config
                        && config.containsKey(KeycloakIdentityBrokerAdapter.CONNECTION_KEY))
                .map(provider -> (String) provider.get("alias")).filter(settlement.leftovers()::contains).toList();
    }

    private void remove(String alias) {

        log.warn("Removing identity provider {}, which a write to a connection left behind", alias);
        KeycloakDeletion.whereAbsenceIsSuccess(restClient.delete()
                .uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), alias),
                "identity-provider/" + alias);
    }

    private void rewriteDomains(String orgId, UnaryOperator<List<OrganizationDomain>> rewrite) {
        var current = wholeOf(restClient, props.realm(), orgId);
        var held = OrganizationDomain.of(current);
        var desired = rewrite.apply(held);
        if (Set.copyOf(desired).equals(Set.copyOf(held))) {
            return;
        }
        current.put("domains", desired);
        replace(restClient, props.realm(), orgId, current);
    }

    /** Everything Keycloak holds about an Organization. A search answers with the basic fields only. */
    static Map<String, Object> wholeOf(RestClient restClient, String realm, String orgId) {
        var whole = restClient.get().uri("/admin/realms/{realm}/organizations/{orgId}", realm, orgId).retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {
                });
        if (whole == null) {
            throw new RestClientException("GET organization " + orgId + " returned no body");
        }
        return new LinkedHashMap<>(whole);
    }

    /** Keycloak drops what {@code whole} leaves out, so it starts from {@link #wholeOf}. */
    static void replace(RestClient restClient, String realm, String orgId, Map<String, Object> whole) {
        restClient.put().uri("/admin/realms/{realm}/organizations/{orgId}", realm, orgId)
                .contentType(MediaType.APPLICATION_JSON).body(whole).retrieve().toBodilessEntity();
    }

    /**
     * Links the identity provider to the organization as a {@code MANAGED} link with auto-membership - see
     * {@link OrganizationLink} for why that has to be written explicitly.
     *
     * <p>
     * The request body is a <strong>bare JSON string</strong> holding the alias ({@code "acme-okta"}), not an object.
     * Verified live against Keycloak 26.6: the object form {@code {"alias":"acme-okta"}} is rejected with
     * {@code 400 Identity provider not found with the given alias}, while the bare string returns 204.
     *
     * <p>
     * A failed link is fatal. It used to be swallowed: any 400 was tolerated on the belief that Keycloak 26 reports an
     * already-linked provider that way. It does not - an already-linked provider returns
     * {@code 409 Identity provider already associated to the organization}, also verified live - so the tolerated 400
     * was never the benign case it claimed to be. It was the object-shaped body being rejected on every single call,
     * which meant no connection was ever linked to its organization and the defect stayed invisible for the life of the
     * feature.
     *
     * <p>
     * Genuine already-linked is therefore established by reading the organization's identity providers rather than by
     * interpreting a status code. A 409 is still tolerated, but only as the narrow race where a concurrent upsert won
     * between that read and this write. The link's settings are written whenever the read did not show them already
     * {@code MANAGED}, which includes every link this call has just created.
     */
    void linkIdentityProvider(String orgId, String alias) {
        var link = linkOf(orgId, alias);
        if (link.map(OrganizationLink::isManaged).orElse(false)) {
            return;
        }
        if (link.isEmpty()) {
            restClient.post()
                    .uri("/admin/realms/{realm}/organizations/{orgId}/identity-providers", props.realm(), orgId)
                    .contentType(MediaType.APPLICATION_JSON).body(asJsonString(alias)).<Void>exchange((req, res) -> {
                        var status = res.getStatusCode();
                        if (status.is2xxSuccessful() || status == HttpStatus.CONFLICT) {
                            return null;
                        }
                        throw new RestClientException(
                                "POST org/" + orgId + "/identity-providers for alias " + alias + " failed: " + status);
                    });
        }
        restClient.put()
                .uri("/admin/realms/{realm}/organizations/{orgId}/identity-providers/{alias}", props.realm(), orgId,
                        alias)
                .contentType(MediaType.APPLICATION_JSON).body(OrganizationLink.MANAGED_SETTINGS).retrieve()
                .toBodilessEntity();
    }

    private List<Map<String, Object>> providersOf(String orgId) {

        var linked = restClient.get()
                .uri("/admin/realms/{realm}/organizations/{orgId}/identity-providers", props.realm(), orgId).retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        return linked == null ? List.of() : linked;
    }

    /** This organization's link to {@code alias}, or empty when the provider is not linked to it. */
    private Optional<OrganizationLink> linkOf(String orgId, String alias) {
        var provider = providersOf(orgId).stream().filter(idp -> alias.equals(idp.get("alias"))).findFirst();
        return provider.map(idp -> OrganizationLink.of(idp).stream().filter(link -> orgId.equals(link.organizationId()))
                .findFirst().orElse(new OrganizationLink(orgId, false, null)));
    }

    /**
     * Quotes the alias into a JSON string literal.
     *
     * <p>
     * Passing the raw alias as the body would send it through {@code StringHttpMessageConverter}, which writes the
     * characters verbatim and produces an unquoted token that is not valid JSON. Keycloak 26.6 happens to accept that
     * too, but only because its parser is lenient. Sending the literal Keycloak's API documents keeps this working if
     * that leniency ever goes away. Aliases are generated from {@code [a-z0-9-]} only, so there is nothing to escape.
     */
    private static String asJsonString(String alias) {
        return "\"" + alias + "\"";
    }
}

package dev.axonia.broker.adapter.out.identity;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;

/**
 * Keycloak-backed {@link OrganizationMembershipSource}.
 *
 * <p>
 * Calls the Keycloak Admin REST API ({@code GET /admin/realms/{realm}/organizations/members/{memberId}/organizations},
 * KC 26+) to enumerate the Organizations a subject is a member of. The call goes out as the service account, whose
 * token the admin client keeps and renews. The service account needs {@code view-users} plus organization read on
 * {@code realm-management}.
 *
 * <p>
 * <strong>Admin-path read - never on the RLS write path.</strong> This adapter reads membership for the given
 * {@code sub} only and must not resolve the active Organization, so an Org-scoped token can still enumerate peer Orgs.
 * No caching: switcher reads must be live so newly-added memberships appear immediately.
 */
@Component
public class KeycloakOrganizationMembershipAdapter implements OrganizationMembershipSource {

    private final RestClient restClient;
    private final KeycloakGroupsProperties properties;

    public KeycloakOrganizationMembershipAdapter(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public List<OrganizationMembership> membershipsFor(String subject) {
        var raw = restClient.get().uri("/admin/realms/{realm}/organizations/members/{memberId}/organizations",
                properties.realm(), subject).retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        if (raw == null) {
            return List.of();
        }
        return raw.stream().map(this::toMembership).toList();
    }

    /**
     * Maps one Keycloak organization element to an {@link OrganizationMembership}. The axonia organization id is the KC
     * org {@code alias}, which is the identity Keycloak enforces uniqueness on and the one
     * {@code KeycloakIdentityBrokerAdapter} matches and sets. {@code displayName} is the KC org {@code name}, which is
     * free to differ.
     *
     * <p>
     * There is no {@code name} fallback: Keycloak persists an alias for every organization, defaulting it to the name
     * when a create omits it, so an element without one cannot occur. Falling back to {@code name} would not be a
     * safety net anyway - for an org named {@code Default} with alias {@code default} it yields the wrong RLS key.
     *
     * <p>
     * An alias-less element is therefore impossible, and if it ever happens it must fail loudly here rather than emit a
     * membership whose id is {@code null}: that id becomes {@code app.current_org}, and a null tenant key must never
     * reach the RLS path. The check lives in this adapter, not in a compact constructor on the port record, because the
     * invariant it guards is a Keycloak wire-format one - the port is also constructed from the hub side, which has no
     * Keycloak payload to name in the failure message.
     */
    private OrganizationMembership toMembership(Map<String, Object> element) {
        var alias = (String) element.get("alias");
        if (alias == null) {
            throw new IllegalStateException("Keycloak returned an organization without an alias (name='"
                    + element.get("name") + "') - the alias is the axonia organization id and the RLS key");
        }
        return new OrganizationMembership(alias, (String) element.get("name"));
    }
}

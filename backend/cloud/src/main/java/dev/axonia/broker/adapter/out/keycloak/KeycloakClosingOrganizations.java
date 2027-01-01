package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.ClosingOrganizationAdmin;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

/**
 * Reads and settles what an Organization still holds in Keycloak before it is deleted. A provider counts as a
 * connection's only by the key provisioning writes, and as this Organization's only when no other one is linked to it.
 */
@Component
class KeycloakClosingOrganizations implements ClosingOrganizationAdmin {

    static final int PAGE = 100;

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
    };

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakClosingOrganizations(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {

        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public void removeConnections(String organizationId) {

        idOf(organizationId).ifPresent(id -> restClient.get()
                .uri("/admin/realms/{realm}/organizations/{id}/identity-providers", props.realm(), id).retrieve()
                .requiredBody(LIST).stream().filter(provider -> isConnectionOf(id, provider))
                .map(provider -> (String) provider.get("alias")).forEach(this::remove));
    }

    @Override
    public List<String> managedMembersOf(String organizationId) {

        return idOf(organizationId).map(this::managedMembers).orElse(List.of());
    }

    private List<String> managedMembers(String id) {

        var members = new ArrayList<String>();
        List<Map<String, Object>> page;
        var first = 0;
        do {
            page = restClient.get().uri(
                    "/admin/realms/{realm}/organizations/{id}/members?membershipType=MANAGED&first={first}&max={max}",
                    props.realm(), id, first, PAGE).retrieve().requiredBody(LIST);
            page.stream().filter(member -> !"UNMANAGED".equals(member.get("membershipType")))
                    .forEach(member -> members.add((String) member.get("id")));
            first += PAGE;
        } while (page.size() == PAGE);
        return List.copyOf(members);
    }

    private static boolean isConnectionOf(String id, Map<String, Object> provider) {

        return provider.get("config") instanceof Map<?, ?> config
                && config.containsKey(KeycloakIdentityBrokerAdapter.CONNECTION_KEY)
                && OrganizationLink.of(provider).stream().allMatch(link -> id.equals(link.organizationId()));
    }

    private void remove(String alias) {

        KeycloakDeletion.whereAbsenceIsSuccess(restClient.delete()
                .uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), alias),
                "identity-provider/" + alias);
    }

    private Optional<String> idOf(String organizationId) {

        return KeycloakOrganizations.findByAlias(restClient, props.realm(), organizationId)
                .map(organization -> (String) organization.get("id"));
    }
}

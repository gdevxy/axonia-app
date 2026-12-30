package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.RealmAccounts;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.RealmAccount;

/**
 * Every user of the deployment's realm, read page by page through the Keycloak Admin API with the service account's
 * {@code view-users} role.
 *
 * <p>
 * {@code briefRepresentation=false} because the brief representation is the one Keycloak may trim, and the creation
 * time a backfilled account's {@code first_seen_at} is taken from must be there. A short page is the last one: Keycloak
 * returns exactly {@code max} users while more remain.
 *
 * <p>
 * Offset paging over a live realm can skip a user when somebody signs up mid-walk: the newcomer, and whoever their
 * arrival pushes across a page boundary. Either is recorded on their next sign-in.
 */
@Component
public class KeycloakRealmAccounts implements RealmAccounts {

    static final int PAGE_SIZE = 100;

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakRealmAccounts(@Qualifier("keycloakAdminRestClient") RestClient restClient, KeycloakGroupsProperties props) {

        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public List<RealmAccount> all() {

        var accounts = new ArrayList<RealmAccount>();
        List<Map<String, Object>> page;
        var first = 0;
        do {
            page = page(first);
            page.stream().map(RealmAccount::from).forEach(accounts::add);
            first += PAGE_SIZE;
        } while (page.size() == PAGE_SIZE);
        return accounts;
    }

    private List<Map<String, Object>> page(int first) {

        var users = restClient
                .get().uri("/admin/realms/{realm}/users?first={first}&max={max}&briefRepresentation=false",
                        props.realm(), first, PAGE_SIZE)
                .retrieve().body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        return users == null ? List.of() : users;
    }
}

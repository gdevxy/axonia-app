package dev.axonia.broker.adapter.out.identity;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.identity.api.spi.IdentityAccounts;

/**
 * Keycloak Admin-API adapter for the account a person signs in with: the Keycloak user whose id is their {@code sub}.
 */
@Component
class KeycloakAccountsAdapter implements IdentityAccounts {

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakAccountsAdapter(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public void deleteAccount(String subject) {
        restClient.delete().uri("/admin/realms/{realm}/users/{id}", props.realm(), subject)
                .<Void>exchange((req, res) -> {
                    var status = res.getStatusCode();
                    if (status.is2xxSuccessful() || status == HttpStatus.NOT_FOUND) {
                        // 2xx = deleted; 404 = already absent - both are success per the port contract.
                        return null;
                    }
                    throw new RestClientException("DELETE users/" + subject + " failed: " + status);
                });
    }
}

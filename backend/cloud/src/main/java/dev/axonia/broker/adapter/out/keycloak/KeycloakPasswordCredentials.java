package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.RealmAccount;

/**
 * Reads the kinds of credential a Keycloak user holds; Keycloak never returns the secrets themselves. It does not say
 * there that a password is temporary: the account's pending {@code UPDATE_PASSWORD} does.
 */
@Component
class KeycloakPasswordCredentials implements PasswordCredentials {

    private static final String PASSWORD = "password";

    private static final ParameterizedTypeReference<List<Map<String, Object>>> CREDENTIALS = new ParameterizedTypeReference<>() {
    };

    private static final ParameterizedTypeReference<Map<String, Object>> USER = new ParameterizedTypeReference<>() {
    };

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakPasswordCredentials(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public boolean hasPassword(String subject) {

        return holdsPassword(subject) && !awaitsPassword(subject);
    }

    private boolean awaitsPassword(String subject) {

        return RealmAccount.from(restClient.get().uri("/admin/realms/{realm}/users/{id}", props.realm(), subject)
                .retrieve().requiredBody(USER)).awaitingPassword();
    }

    private boolean holdsPassword(String subject) {

        var credentials = restClient.get().uri("/admin/realms/{realm}/users/{id}/credentials", props.realm(), subject)
                .retrieve().requiredBody(CREDENTIALS);
        return credentials.stream().anyMatch(credential -> PASSWORD.equals(credential.get("type")));
    }
}

package dev.axonia.broker.configuration;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.springframework.web.client.RestClient;

import dev.axonia.broker.adapter.out.keycloak.KeycloakAdminAuthorization;

/** The Keycloak admin client as the application wires it, on a builder a test has bound to its own mock server. */
public final class KeycloakAdminClients {

    static final Clock FIXED = Clock.fixed(Instant.parse("2020-01-01T00:00:00Z"), ZoneOffset.UTC);

    private KeycloakAdminClients() {
    }

    public static RestClient on(RestClient.Builder bound, KeycloakGroupsProperties props) {
        return on(bound, props, FIXED);
    }

    public static RestClient on(RestClient.Builder bound, KeycloakGroupsProperties props, Clock clock) {
        return KeycloakAdminAuthorization.adminClient(bound, props, clock);
    }
}

package dev.axonia.broker.adapter.out.keycloak;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Connection succession matches a member by address, and the whole safety of that rests on an address naming at most
 * one person in the realm. Keycloak's default happens to be right; a default is not a decision, and this is the only
 * thing that would notice it changing.
 */
@Tag("integration")
class RealmEmailUniquenessTest {

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void anAddressNamesAtMostOnePersonInEveryRealmAxoniaImports() throws Exception {

        for (var realm : new String[]{"axonia-dev", "customer-acme"}) {
            var representation = JSON.readTree(adminGet("/admin/realms/" + realm));
            assertThat(representation.get("duplicateEmailsAllowed").asBoolean())
                    .as("realm '%s' allows two people to hold one address, which defeats connection succession", realm)
                    .isFalse();
        }
    }

    private static String adminGet(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + SharedKeycloak.adminToken()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }
}

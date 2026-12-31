package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientResponseException;

import dev.axonia.shared.api.error.ConflictException;

/**
 * The one rule every read of an identity provider by alias follows: a 404 is absence, a 2xx is the stored
 * representation, and every other status is thrown.
 *
 * <p>
 * Stated once because three readers need exactly this answer and each used to read any non-2xx as absence: the upsert's
 * ownership check, verification, and the reroute. With the service-account token cached, Keycloak can refuse one (a
 * rotated realm key, a not-before push, a restart), and a 401 read as absence became a false "not present in the realm"
 * verdict, a create that collided on 409, or a reroute that quietly did nothing. Thrown, it fails the call the way a
 * Keycloak outage does, and the token interceptor has already dropped the refused token, so the next call mints a fresh
 * one.
 */
final class KeycloakIdentityProviders {

    private static final ParameterizedTypeReference<Map<String, Object>> REPRESENTATION = new ParameterizedTypeReference<>() {
    };

    private KeycloakIdentityProviders() {
    }

    static Optional<Map<String, Object>> find(RestClient restClient, String realm, String alias) {

        return Optional.ofNullable(
                restClient.get().uri("/admin/realms/{realm}/identity-provider/instances/{alias}", realm, alias)
                        .exchange((request, response) -> representationOrAbsent(response)));
    }

    private static Map<String, Object> representationOrAbsent(ConvertibleClientHttpResponse response)
            throws IOException {

        var status = response.getStatusCode();
        if (status.isSameCodeAs(HttpStatus.NOT_FOUND)) {
            return null;
        }
        if (!status.is2xxSuccessful()) {
            throw failure(response);
        }
        return response.bodyTo(REPRESENTATION);
    }

    private static RestClientResponseException failure(ConvertibleClientHttpResponse response) throws IOException {

        var status = response.getStatusCode();
        var body = response.getBody().readAllBytes();
        return status.is5xxServerError()
                ? HttpServerErrorException.create(status, response.getStatusText(), response.getHeaders(), body, null)
                : HttpClientErrorException.create(status, response.getStatusText(), response.getHeaders(), body, null);
    }

    /**
     * A provider is a connection's own when its rows name the alias, or when the provider carries the connection's
     * marker: a domain that lost its row keeps the provider the connection made for it.
     */
    static void requireOwned(Map<String, Object> provider, String alias, String baseAlias, List<String> owned) {
        var marked = provider.get("config") instanceof Map<?, ?> config
                && baseAlias.equals(config.get(KeycloakIdentityBrokerAdapter.CONNECTION_KEY));
        if (!marked && !owned.contains(alias)) {
            throw new ConflictException("sso_alias_in_use",
                    "The identity provider alias " + alias + " is already in use.");
        }
    }
}

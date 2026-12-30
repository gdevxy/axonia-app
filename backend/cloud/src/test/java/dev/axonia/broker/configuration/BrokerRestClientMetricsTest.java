package dev.axonia.broker.configuration;

import java.io.IOException;
import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.OutboundCallProbe;
import dev.axonia.broker.adapter.out.http.HttpOpenIdDiscovery;
import dev.axonia.broker.application.BrokerMeters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The broker's two clients count what they send. Asserted on the beans the configuration classes actually build,
 * because the counting lives on an interceptor attached there: a test that built its own {@code RestClient} would pass
 * against a bean that had lost it.
 *
 * <p>
 * The SSO discovery client is the one that is not a vendor at all: its host is whichever issuer a customer typed, which
 * is exactly why its tag is fixed rather than derived.
 */
class BrokerRestClientMetricsTest {

    @Test
    void theKeycloakAdminClientCountsBothOutcomesAndItsOwnTokenRequest() throws IOException {

        try (var probe = new OutboundCallProbe(new BrokerMeters())) {
            var keycloak = new KeycloakGroupsProperties(probe.baseUrl(), "axonia-dev", "axonia-admin", "secret");
            var client = new KeycloakIdpConfig(keycloak, Clock.systemUTC()).keycloakAdminRestClient(
                    RestClient.builder(), ClientHttpRequestFactoryBuilder.detect(), HttpClientSettings.defaults(),
                    probe.metrics());

            exercise(client, probe);

            // the token request, then the answered call; the refused call reuses the token
            assertThat(probe.calls("keycloak", "success")).isEqualTo(2.0);
            assertThat(probe.calls("keycloak", "failure")).isEqualTo(1.0);
        }
    }

    /**
     * Exercised on the bean rather than through {@link HttpOpenIdDiscovery}, which is the only way this one can be
     * proven at all: the adapter refuses a plaintext loopback destination before a byte leaves, so no probe URL can
     * reach the client through it. That refusal is the SSRF control and is asserted in the adapter's own suite.
     */
    @Test
    void theSsoDiscoveryClientCountsUnderItsOwnName() throws IOException {

        try (var probe = new OutboundCallProbe(new BrokerMeters())) {
            var client = new SsoDiscoveryConfig().ssoDiscoveryRestClient(RestClient.builder(),
                    HttpClientSettings.defaults(), ClientHttpRequestFactoryBuilder.detect(), probe.metrics());

            exercise(client, probe);

            assertThat(probe.calls("sso-discovery", "success")).isEqualTo(1.0);
            assertThat(probe.calls("sso-discovery", "failure")).isEqualTo(1.0);
        }
    }

    private static void exercise(RestClient client, OutboundCallProbe probe) {

        client.get().uri(probe.ok()).retrieve().toBodilessEntity();
        assertThatThrownBy(() -> client.get().uri(probe.refused()).retrieve().toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }
}

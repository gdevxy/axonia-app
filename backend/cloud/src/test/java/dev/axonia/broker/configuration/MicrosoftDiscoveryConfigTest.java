package dev.axonia.broker.configuration;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.OutboundCallProbe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Asserted on the bean the configuration class builds, because the counting lives on an interceptor attached there: a
 * test that built its own {@code RestClient} would pass against a bean that had lost it.
 */
class MicrosoftDiscoveryConfigTest {

    @Test
    void theDiscoveryClientCountsBothOutcomesUnderTheEntraName() throws IOException {

        try (var probe = new OutboundCallProbe()) {
            var client = new MicrosoftDiscoveryConfig().microsoftDiscoveryRestClient(RestClient.builder(),
                    probe.metrics(), "https://login.microsoftonline.com");

            client.get().uri(probe.ok()).retrieve().toBodilessEntity();
            assertThatThrownBy(() -> client.get().uri(probe.refused()).retrieve().toBodilessEntity())
                    .isInstanceOf(HttpClientErrorException.Unauthorized.class);

            assertThat(probe.calls("entra", "success")).isEqualTo(1.0);
            assertThat(probe.calls("entra", "failure")).isEqualTo(1.0);
        }
    }
}

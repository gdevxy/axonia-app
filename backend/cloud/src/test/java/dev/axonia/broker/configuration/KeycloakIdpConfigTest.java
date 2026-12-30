package dev.axonia.broker.configuration;

import java.time.Clock;

import org.junit.jupiter.api.Test;

import dev.axonia.shared.api.http.OutboundHost;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakIdpConfigTest {

    @Test
    void keycloakOutboundHost() {

        // given
        var config = new KeycloakIdpConfig(
                new KeycloakGroupsProperties("https://idp.customer.example", "axonia", "client", "secret"),
                Clock.systemUTC());

        // when
        var actual = config.keycloakOutboundHost();

        // then
        assertThat(actual).isEqualTo(new OutboundHost("https://idp.customer.example"));
    }
}

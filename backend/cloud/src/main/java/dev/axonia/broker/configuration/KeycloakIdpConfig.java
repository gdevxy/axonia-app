package dev.axonia.broker.configuration;

import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.adapter.out.keycloak.KeycloakAdminAuthorization;
import dev.axonia.broker.application.BrokerMeters;
import dev.axonia.shared.api.http.OutboundHost;
import dev.axonia.shared.api.metrics.IntegrationMetrics;

/**
 * Wires the Keycloak admin client every {@code Keycloak*} adapter in this package calls the Admin API through. It
 * carries the {@code axonia-svc} service account's client-credentials token (ADR-0008), minted once and renewed a
 * minute before it expires, so no adapter handles a token. The {@link RestClient} bean is scoped to Keycloak admin
 * calls - it must not be used on the request-time authorisation path.
 *
 * <p>
 * The read ceiling is narrowed below the application default because a hung Keycloak would otherwise hold a servlet
 * thread for one of up to four sequential calls on the person-detail path alone. The connect ceiling is left at the
 * application default. This bean is shared by every Keycloak admin adapter, so the value is kept conservative rather
 * than tuned to any one caller.
 */
@Configuration
@EnableConfigurationProperties(KeycloakGroupsProperties.class)
class KeycloakIdpConfig {

    /**
     * Injected here rather than as parameters of the bean method below, which PMD's ExcessiveParameterList refuses at
     * five. The same idiom {@code MediaConfig} already uses for its own bound properties.
     */
    private final KeycloakGroupsProperties props;
    private final Clock clock;

    KeycloakIdpConfig(KeycloakGroupsProperties props, Clock clock) {

        this.props = props;
        this.clock = clock;
    }

    @Bean
    RestClient keycloakAdminRestClient(RestClient.Builder builder, ClientHttpRequestFactoryBuilder<?> factories,
            HttpClientSettings settings, IntegrationMetrics metrics) {
        return KeycloakAdminAuthorization.adminClient(builder.baseUrl(props.baseUrl())
                .requestFactory(factories.build(settings.withReadTimeout(Duration.ofSeconds(5))))
                .requestInterceptor(metrics.interceptor(BrokerMeters.KEYCLOAK)), props, clock);
    }

    /** Keeps this deployment's own Keycloak host as its own {@code client.name}, whichever host that is. */
    @Bean
    OutboundHost keycloakOutboundHost() {

        return new OutboundHost(props.baseUrl());
    }
}

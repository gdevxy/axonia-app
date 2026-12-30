package dev.axonia.broker.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.adapter.out.http.MicrosoftDiscoveryTenantDirectory;
import dev.axonia.shared.api.metrics.IntegrationMetrics;
import dev.axonia.shared.api.metrics.IntegrationMetrics.Integration;

/**
 * Wires the client {@link MicrosoftDiscoveryTenantDirectory} reads Microsoft's per-domain OpenID discovery documents
 * with. Built from the auto-configured builder so it carries the application's connect and read ceilings, which is what
 * bounds a lookup on a domain the claimant chose. Tagged {@code entra} like the other clients that call the Microsoft
 * login endpoint: it is one vendor, and splitting it would answer a question no alert asks.
 */
@Configuration
public class MicrosoftDiscoveryConfig {

    @Bean
    RestClient microsoftDiscoveryRestClient(RestClient.Builder builder, IntegrationMetrics metrics,
            @Value("${axonia.idp.microsoft.base-url:https://login.microsoftonline.com}") String baseUrl) {
        return builder.baseUrl(baseUrl).requestInterceptor(metrics.interceptor(Integration.ENTRA)).build();
    }
}

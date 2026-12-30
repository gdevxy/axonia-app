package dev.axonia.broker.configuration;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.adapter.out.http.HttpOpenIdDiscovery;
import dev.axonia.broker.adapter.out.http.OutboundFetchGuard;
import dev.axonia.broker.adapter.out.http.SamlMetadataSource;
import dev.axonia.broker.application.BrokerMeters;
import dev.axonia.shared.api.metrics.IntegrationMetrics;

/**
 * Wires the outbound client whose host axonia does not choose.
 *
 * <p>
 * Every other {@code RestClient} bean in this application is pinned to a {@code baseUrl} an operator configured. This
 * one deliberately has none: both {@link HttpOpenIdDiscovery} and {@link SamlMetadataSource} fetch a document from
 * whichever address a customer's administrator supplied, so the destination arrives per call. It is still a bean rather
 * than a client either adapter builds for itself, for two reasons - it inherits the application's connect and read
 * ceilings from the auto-configured builder, which is what bounds a customer's hung endpoint, and it keeps
 * {@link IntegrationMetrics}'s promise that counting is attached at every bean definition rather than remembered at
 * every call site.
 *
 * <p>
 * The tag is fixed rather than read off the host for the reason {@code CHAT}'s is: a tag derived from a
 * customer-supplied URL grows one metric series per tenant and silently exhausts the export ceiling.
 */
@Configuration
public class SsoDiscoveryConfig {

    /**
     * Redirects are refused rather than followed, the same deliberate override {@code CommunicationConfig} makes for
     * the chat webhook client and for the same reason - the client this application ships with follows one by default.
     *
     * <p>
     * This is not a nicety, it is half of the SSRF control shared by both this bean's callers through
     * {@link OutboundFetchGuard}. {@link HttpOpenIdDiscovery} and {@link SamlMetadataSource} both refuse every
     * destination that resolves outside the public address ranges, but that check can only see the host it was given. A
     * public host that answers {@code 302 Location: http://169.254.169.254/...} - or at any {@code .internal} service
     * name this deployment can reach - walks straight past that check if the transport chases it, and the destination
     * is typed by whoever holds {@code sso:write}. Refusing the hop means a redirect is simply not a 2xx, so both
     * callers read it as "nothing usable answered" and the fetch ends there.
     *
     * <p>
     * A real OpenID provider does not need the hop: its discovery document is required to be served at the issuer's own
     * {@code /.well-known/openid-configuration}, and a provider that redirects it is one whose issuer was written down
     * wrong. Nor does a real SAML identity provider: its federation metadata is served directly at the descriptor URL
     * the connection was given. Either way, a redirect is exactly the finding this check exists to report.
     *
     * <p>
     * {@code factoryBuilder} is the same {@link ClientHttpRequestFactoryBuilder} bean
     * {@code RestClientAutoConfiguration} itself resolves from {@code spring.http.clients.factory}, never
     * {@code detect()} called again here, for the reason {@code CommunicationConfig} sets out at length: calling
     * {@code detect()} a second time would silently stop tracking that property.
     */
    @Bean
    RestClient ssoDiscoveryRestClient(RestClient.Builder builder, HttpClientSettings httpClientSettings,
            ClientHttpRequestFactoryBuilder<?> factoryBuilder, IntegrationMetrics metrics) {

        var noRedirects = factoryBuilder.build(httpClientSettings.withRedirects(HttpRedirects.DONT_FOLLOW));
        return builder.requestFactory(noRedirects).requestInterceptor(metrics.interceptor(BrokerMeters.SSO_DISCOVERY))
                .build();
    }
}

package dev.axonia.broker.configuration;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

import dev.axonia.broker.adapter.out.http.HttpOpenIdDiscovery;
import dev.axonia.broker.application.BrokerMeters;
import dev.axonia.shared.api.metrics.IntegrationMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The redirect refusal, exercised against a real loopback server rather than a mocked request factory, for the reason
 * {@code ChatTransportTest} gives about its own: the policy lives on the request factory the bean method builds, and a
 * test that never sends a request would pass against a bean that had lost it.
 */
class SsoDiscoveryConfigTest {

    /**
     * The concrete attack. The issuer is typed by whoever holds {@code sso:write}; {@link HttpOpenIdDiscovery}'s
     * address check passes it because the host really is public, and the hop is where the private destination arrives.
     * A client that followed it would turn the setup walk's cheapest button into blind SSRF against anything this
     * deployment can reach.
     */
    @Test
    void theDiscoveryClientDoesNotFollowARedirect() throws IOException {

        var httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        httpServer.start();
        try {
            var redirectTargetHits = new AtomicInteger();
            httpServer.createContext("/redirect-target", exchange -> {
                redirectTargetHits.incrementAndGet();
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
            });
            var port = httpServer.getAddress().getPort();
            httpServer.createContext("/.well-known/openid-configuration", exchange -> {
                exchange.getResponseHeaders().add("Location", "http://127.0.0.1:" + port + "/redirect-target");
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            });

            var client = new SsoDiscoveryConfig().ssoDiscoveryRestClient(RestClient.builder(),
                    HttpClientSettings.defaults(), ClientHttpRequestFactoryBuilder.detect(),
                    new IntegrationMetrics(new SimpleMeterRegistry(), List.of(new BrokerMeters())));

            var status = client.get().uri("http://127.0.0.1:" + port + "/.well-known/openid-configuration")
                    .exchange((request, response) -> response.getStatusCode().value());

            assertThat(status).isEqualTo(302);
            assertThat(redirectTargetHits).hasValue(0);
        } finally {
            httpServer.stop(0);
        }
    }
}

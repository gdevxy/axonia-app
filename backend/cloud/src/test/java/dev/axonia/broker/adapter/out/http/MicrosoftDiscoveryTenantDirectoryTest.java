package dev.axonia.broker.adapter.out.http;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MicrosoftDiscoveryTenantDirectoryTest {

    private static final String BASE = "https://login.microsoftonline.com";
    private static final String TENANT = "a1b2c3d4-0000-4000-8000-0123456789ab";

    private MockRestServiceServer server;
    private MicrosoftDiscoveryTenantDirectory directory;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        directory = new MicrosoftDiscoveryTenantDirectory(builder.build());
    }

    @Test
    void readsTheTenantOutOfTheIssuer() {
        server.expect(requestTo(BASE + "/acme.example/v2.0/.well-known/openid-configuration")).andRespond(
                withSuccess("{\"issuer\":\"" + BASE + "/" + TENANT + "/v2.0\"}", MediaType.APPLICATION_JSON));

        assertThat(directory.tenantOf("acme.example")).contains(TENANT);
    }

    @Test
    void answersEmptyForADomainInNoTenant() {
        server.expect(requestTo(BASE + "/nowhere.example/v2.0/.well-known/openid-configuration")).andRespond(
                withBadRequest().body("{\"error\":\"invalid_tenant\"}").contentType(MediaType.APPLICATION_JSON));

        assertThat(directory.tenantOf("nowhere.example")).isEmpty();
    }

    @Test
    void answersEmptyRatherThanThrowingWhenTheIssuerIsNotShaped() {
        server.expect(requestTo(BASE + "/odd.example/v2.0/.well-known/openid-configuration"))
                .andRespond(withSuccess("{\"issuer\":\"https://example.test/\"}", MediaType.APPLICATION_JSON));

        assertThat(directory.tenantOf("odd.example")).isEmpty();
    }

    @Test
    void answersEmptyWhenTheDiscoveryDocumentCarriesNoIssuer() {
        server.expect(requestTo(BASE + "/bare.example/v2.0/.well-known/openid-configuration"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(directory.tenantOf("bare.example")).isEmpty();
    }

    @Test
    void answersEmptyWithoutLookingUpANullDomain() {
        assertThat(directory.tenantOf(null)).isEmpty();

        server.verify();
    }

    @Test
    void answersEmptyWithoutLookingUpABlankDomain() {
        assertThat(directory.tenantOf("   ")).isEmpty();

        server.verify();
    }

    @Test
    void answersEmptyRatherThanThrowingWhenTheTransportFails() {
        server.expect(requestTo(BASE + "/unreachable.example/v2.0/.well-known/openid-configuration"))
                .andRespond(withException(new IOException("connection reset")));

        assertThat(directory.tenantOf("unreachable.example")).isEmpty();
    }
}

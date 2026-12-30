package dev.axonia;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("DEV")
class AxoniaApplicationTests {

    private static final String METER = "http.client.requests";

    private static final String CLIENT_NAME = "client.name";

    @Autowired
    private MeterRegistry registry;

    @Autowired
    private Environment environment;

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
    }

    @Test
    void theOAuth2ClientStaysOffTheSecurityChains() {

        assertThat(context.getBeanNamesForType(ClientRegistrationRepository.class)).isEmpty();
        assertThat(context.getBeanNamesForType(OAuth2AuthorizedClientService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(OAuth2AuthorizedClientRepository.class)).isEmpty();
        assertThat(context.getBeanNamesForType(OAuth2AuthorizedClientManager.class)).isEmpty();
        assertThat(context.getBeansOfType(SecurityFilterChain.class).values().stream()
                .flatMap(chain -> chain.getFilters().stream()).map(filter -> filter.getClass().getName()).toList())
                .isNotEmpty().noneMatch(name -> name.startsWith("org.springframework.security.oauth2.client"));
    }

    @Test
    void outboundCallsToKeycloakKeepTheirOwnClientName() {

        // given
        var keycloak = hostOf("axonia.idp.keycloak.base-url");

        // when
        var recorded = new String[]{clientNameRecordedFor(keycloak), clientNameRecordedFor("somewhere.else.test")};

        // then
        assertThat(recorded).containsExactly(keycloak, "other");
    }

    private String hostOf(String property) {

        return URI.create(environment.getRequiredProperty(property)).getHost();
    }

    private String clientNameRecordedFor(String host) {

        var timer = Timer.builder(METER).tag(CLIENT_NAME, host).tag("uri", "/" + getClass().getSimpleName())
                .register(registry);
        try {
            return timer.getId().getTag(CLIENT_NAME);
        } finally {
            registry.remove(timer);
        }
    }
}

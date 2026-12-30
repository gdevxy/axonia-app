package dev.axonia.support.configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import dev.axonia.RepositoryRoot;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The backend and the Keycloak realm send through the same SMTP relay, and the Railway variable holding its password is
 * named {@code SMTP_PASSWORD} on both services. Nothing else reads either file's password line before a deploy, so a
 * rename on one side only would surface as a refused boot, or, on the realm side, as an empty SMTP password the next
 * time a realm is imported fresh.
 */
class SmtpRelaySettingsTest {

    private static final String SMTP_PASSWORD = "${SMTP_PASSWORD}";

    private final Properties production = productionProperties();

    private final JsonNode realmSmtpServer = realmSmtpServer();

    @Test
    void theBackendReadsTheRelayPasswordFromSmtpPassword() {

        // when / then
        assertThat(production.getProperty("spring.mail.password")).isEqualTo(SMTP_PASSWORD);
    }

    @Test
    void theRealmReadsTheRelayPasswordFromSmtpPassword() {

        // when / then
        assertThat(realmSmtpServer.path("password").asString()).isEqualTo(SMTP_PASSWORD);
    }

    @Test
    void theBackendAndTheRealmUseTheSameRelay() {

        // when / then
        assertThat(realmSmtpServer.path("host").asString()).isEqualTo(production.getProperty("spring.mail.host"));
        assertThat(realmSmtpServer.path("port").asString()).isEqualTo(production.getProperty("spring.mail.port"));
        assertThat(realmSmtpServer.path("user").asString()).isEqualTo(production.getProperty("spring.mail.username"));
    }

    private static Properties productionProperties() {

        var properties = new Properties();
        try (var in = Files.newBufferedReader(Path.of("src/main/resources/application-PROD.properties"))) {
            properties.load(in);
        } catch (IOException e) {
            throw new AssertionError("cannot read application-PROD.properties", e);
        }
        return properties;
    }

    private static JsonNode realmSmtpServer() {

        try {
            return JsonMapper.builder().build()
                    .readTree(Files.readString(RepositoryRoot.file("backend/keycloak/axonia-realm.json")))
                    .path("smtpServer");
        } catch (IOException e) {
            throw new AssertionError("cannot read backend/keycloak/axonia-realm.json", e);
        }
    }
}

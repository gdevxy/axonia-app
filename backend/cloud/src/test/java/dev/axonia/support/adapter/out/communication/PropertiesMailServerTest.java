package dev.axonia.support.adapter.out.communication;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.mail.autoconfigure.MailProperties;

import dev.axonia.communication.api.DeliveryOutcome;
import dev.axonia.communication.api.MailCredentials;
import dev.axonia.communication.api.MailOutcome;
import dev.axonia.communication.api.MailSecurity;
import dev.axonia.communication.api.MailServerSettings;
import dev.axonia.communication.api.MailServerState;
import dev.axonia.support.configuration.CommunicationSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PropertiesMailServerTest {

    private static final CommunicationSender SENDER = new CommunicationSender("axonia@localhost");

    @Test
    void answersTheLocalRelayAsAPlainConnectionWithoutACredential() {

        // when
        var actual = new PropertiesMailServer(mail("localhost", 1025), SENDER).current();

        // then
        assertThat(actual).isEqualTo(MailServerState.configured(MailServerSettings.builder().host("localhost")
                .port(1025).security(MailSecurity.NONE).fromAddress("axonia@localhost").build()));
    }

    @Test
    void answersTheProductionRelayWithStartTlsAndItsCredential() throws IOException {

        // given
        var production = new Properties();
        try (var in = Files.newBufferedReader(Path.of("src/main/resources/application-PROD.properties"))) {
            production.load(in);
        }
        production.setProperty("spring.mail.password", "a-secret");
        var mail = new Binder(new MapConfigurationPropertySource(production)).bind("spring.mail", MailProperties.class)
                .get();

        // when
        var actual = PropertiesMailServer.settingsOf(mail,
                new CommunicationSender(production.getProperty("axonia.communication.from")));

        // then
        assertThat(actual).isEqualTo(MailServerSettings.builder().host("smtp.resend.com").port(2587)
                .security(MailSecurity.STARTTLS).credentials(Optional.of(new MailCredentials("resend", "a-secret")))
                .fromAddress("noreply@axonia.dev").build());
    }

    @Test
    void readsEachSpellingOfImplicitTlsAsTls() {

        // given
        var smtps = mail("smtp.acme.com", 465);
        smtps.setProtocol("smtps");
        var sslEnabled = mail("smtp.acme.com", 465);
        sslEnabled.getSsl().setEnabled(true);
        var sessionProperty = mail("smtp.acme.com", 465);
        sessionProperty.getProperties().put("mail.smtp.ssl.enable", "true");

        // when / then
        assertThat(PropertiesMailServer.settingsOf(smtps, SENDER).security()).isEqualTo(MailSecurity.TLS);
        assertThat(PropertiesMailServer.settingsOf(sslEnabled, SENDER).security()).isEqualTo(MailSecurity.TLS);
        assertThat(PropertiesMailServer.settingsOf(sessionProperty, SENDER).security()).isEqualTo(MailSecurity.TLS);
    }

    @Test
    void aUsernameWithoutAPasswordSendsNoCredential() {

        // given
        var mail = mail("smtp.acme.com", 25);
        mail.setUsername("axonia");

        // when / then
        assertThat(PropertiesMailServer.settingsOf(mail, SENDER).credentials()).isEmpty();
    }

    @Test
    void refusesToStartWithoutAPort() {

        // given
        var mail = mail("smtp.acme.com", 25);
        mail.setPort(null);

        // when / then
        assertThatThrownBy(() -> new PropertiesMailServer(mail, SENDER)).isInstanceOf(NullPointerException.class)
                .hasMessage("spring.mail.port must be set");
    }

    @Test
    void ignoresAnOutcome() {

        // given
        var server = new PropertiesMailServer(mail("localhost", 1025), SENDER);
        var before = server.current();

        // when
        server.recordOutcome(new DeliveryOutcome("any settings", MailOutcome.accepted()));

        // then
        assertThat(server.current()).isSameAs(before);
    }

    private static MailProperties mail(String host, int port) {

        var mail = new MailProperties();
        mail.setHost(host);
        mail.setPort(port);
        return mail;
    }
}

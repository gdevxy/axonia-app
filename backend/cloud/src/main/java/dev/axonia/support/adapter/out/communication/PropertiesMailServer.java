package dev.axonia.support.adapter.out.communication;

import java.util.Objects;
import java.util.Optional;

import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.stereotype.Component;

import dev.axonia.communication.api.DeliveryOutcome;
import dev.axonia.communication.api.MailCredentials;
import dev.axonia.communication.api.MailSecurity;
import dev.axonia.communication.api.MailServerSettings;
import dev.axonia.communication.api.MailServerState;
import dev.axonia.communication.api.spi.MailServer;
import dev.axonia.support.configuration.CommunicationSender;

/**
 * The Cloud's mail server: Boot's spring.mail lines and the Cloud's sender address, read once, always configured. Boot
 * builds the sender SmtpReportDispatcher uses from the same lines.
 */
@Component
final class PropertiesMailServer implements MailServer {

    private static final String SMTPS = "smtps";
    private static final String SSL_ENABLE = "mail.smtp.ssl.enable";
    private static final String STARTTLS_ENABLE = "mail.smtp.starttls.enable";

    private final MailServerState state;

    PropertiesMailServer(MailProperties mail, CommunicationSender sender) {

        state = MailServerState.configured(settingsOf(mail, sender));
    }

    @Override
    public MailServerState current() {

        return state;
    }

    @Override
    public void recordOutcome(DeliveryOutcome outcome) {
        // the Cloud reads its delivery health from the integration metrics
    }

    static MailServerSettings settingsOf(MailProperties mail, CommunicationSender sender) {

        return MailServerSettings.builder().host(mail.getHost())
                .port(Objects.requireNonNull(mail.getPort(), "spring.mail.port must be set")).security(securityOf(mail))
                .credentials(credentialsOf(mail)).fromAddress(sender.from()).build();
    }

    private static MailSecurity securityOf(MailProperties mail) {

        var properties = mail.getProperties();
        if (SMTPS.equals(mail.getProtocol()) || mail.getSsl().isEnabled()
                || Boolean.parseBoolean(properties.get(SSL_ENABLE))) {
            return MailSecurity.TLS;
        }
        return Boolean.parseBoolean(properties.get(STARTTLS_ENABLE)) ? MailSecurity.STARTTLS : MailSecurity.NONE;
    }

    private static Optional<MailCredentials> credentialsOf(MailProperties mail) {

        if (mail.getUsername() == null || mail.getPassword() == null) {
            return Optional.empty();
        }
        return Optional.of(new MailCredentials(mail.getUsername(), mail.getPassword()));
    }
}

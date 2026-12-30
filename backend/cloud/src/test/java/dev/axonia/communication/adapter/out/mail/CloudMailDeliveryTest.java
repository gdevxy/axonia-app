package dev.axonia.communication.adapter.out.mail;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.axonia.Mailpit;
import dev.axonia.communication.api.MailServerState;
import dev.axonia.communication.api.spi.MailServer;
import dev.axonia.communication.application.OutgoingMail;
import dev.axonia.communication.application.port.out.MailDelivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The Cloud sends as before the mail server port: delivery reads the moved spring.mail lines through
 * PropertiesMailServer and connects exactly as Boot's own sender, which SmtpReportDispatcher keeps, would.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class CloudMailDeliveryTest {

    private static final Mailpit MAILPIT = Mailpit.open();

    @Autowired
    private MailDelivery delivery;

    @Autowired
    private MailServer mailServer;

    @Autowired
    private JavaMailSenderImpl bootSender;

    @Autowired
    private ApplicationContext context;

    @DynamicPropertySource
    static void mailpit(DynamicPropertyRegistry registry) {

        registry.add("spring.mail.host", MAILPIT::host);
        registry.add("spring.mail.port", MAILPIT::smtpPort);
    }

    @BeforeEach
    void emptyTheInbox() {

        MAILPIT.clear();
    }

    @Test
    void deliverySendsThroughTheRelayFromTheCloudsSenderAddress() {

        // when
        try (var batch = delivery.open()) {
            batch.send(new OutgoingMail("member@example.com", "Cloud delivery check", "<p>Hi</p>", "Hi", null));
        }

        // then
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(MAILPIT.messages()).containsExactly(
                new Mailpit.Message("axonia@localhost", "", List.of("member@example.com"), "Cloud delivery check")));
    }

    @Test
    void theOneMailServerIsTheCloudsOwnAndAlwaysConfigured() {

        // when
        var actual = context.getBeansOfType(MailServer.class).values();

        // then
        assertThat(actual).singleElement().satisfies(server -> {
            assertThat(server.getClass().getName())
                    .isEqualTo("dev.axonia.support.adapter.out.communication.PropertiesMailServer");
            assertThat(server.current()).isInstanceOf(MailServerState.Configured.class);
        });
    }

    @Test
    void deliveryConnectsExactlyAsBootsOwnSenderDoes() {

        // given
        var settings = ((MailServerState.Configured) mailServer.current()).settings();

        // when
        var actual = MailSenders.build(settings, MailSenders.DELIVERY);

        // then
        assertThat(actual.getProtocol()).isEqualTo(bootSender.getProtocol());
        assertThat(actual.getHost()).isEqualTo(bootSender.getHost());
        assertThat(actual.getPort()).isEqualTo(bootSender.getPort());
        assertThat(actual.getUsername()).isEqualTo(bootSender.getUsername());
        assertThat(actual.getPassword()).isEqualTo(bootSender.getPassword());
        assertThat(actual.getJavaMailProperties()).isEqualTo(bootSender.getJavaMailProperties());
    }
}

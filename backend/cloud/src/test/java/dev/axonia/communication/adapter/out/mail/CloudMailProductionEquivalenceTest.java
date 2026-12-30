package dev.axonia.communication.adapter.out.mail;

import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import dev.axonia.communication.api.MailServerState;
import dev.axonia.communication.api.spi.MailServer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Cloud's two mail paths under the PROD profile, built from the shipped files: delivery's sender from what
 * PropertiesMailServer maps, and Boot's own, which SmtpReportDispatcher sends through. A spring.mail line delivery
 * drops, or a timeout line that drifts from MailSenders.DELIVERY, fails here instead of splitting the two in
 * production.
 */
class CloudMailProductionEquivalenceTest {

    private static final String CHECK_SERVER_IDENTITY = "mail.smtp.ssl.checkserveridentity";

    private final ApplicationContextRunner production = new ApplicationContextRunner()
            .withPropertyValues("spring.config.location=file:src/main/resources/", "SMTP_PASSWORD=a-secret",
                    "AXONIA_SUPPORT_INTAKE_MARKER=" + "m".repeat(32))
            .withInitializer(context -> context.getEnvironment().setActiveProfiles("PROD"))
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
            .withUserConfiguration(TheCloudsMailServer.class);

    @Test
    void deliveryConnectsToTheProductionRelayExactlyAsBootsOwnSenderDoes() {

        production.run(context -> {
            // given
            var boot = context.getBean(JavaMailSenderImpl.class);
            var settings = ((MailServerState.Configured) context.getBean(MailServer.class).current()).settings();

            // when
            var actual = MailSenders.build(settings, MailSenders.DELIVERY);

            // then
            assertThat(actual.getHost()).isEqualTo(boot.getHost()).isEqualTo("smtp.resend.com");
            assertThat(actual.getPort()).isEqualTo(boot.getPort());
            assertThat(actual.getUsername()).isEqualTo(boot.getUsername());
            assertThat(actual.getPassword()).isEqualTo(boot.getPassword()).isEqualTo("a-secret");
            assertThat(actual.getJavaMailProperties()).containsEntry(CHECK_SERVER_IDENTITY, "true");
            assertThat(withoutServerIdentityCheck(actual.getJavaMailProperties()))
                    .isEqualTo(boot.getJavaMailProperties());
        });
    }

    @Test
    void theTimeoutLinesRepeatDeliverysOwnTimeouts() {

        production.run(context -> {
            // when
            var actual = context.getBean(JavaMailSenderImpl.class).getJavaMailProperties();

            // then
            assertThat(actual).containsAllEntriesOf(MailSenders.DELIVERY.asProperties());
        });
    }

    private static Properties withoutServerIdentityCheck(Properties properties) {

        var copy = new Properties();
        copy.putAll(properties);
        copy.remove(CHECK_SERVER_IDENTITY);
        return copy;
    }

    /** The Cloud's adapter and the sender address it binds, without the rest of the support module. */
    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan("dev.axonia.support.configuration")
    @ComponentScan(basePackages = "dev.axonia.support.adapter.out.communication", useDefaultFilters = false, includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = "dev\\.axonia\\.support\\.adapter\\.out\\.communication\\.PropertiesMailServer"))
    static class TheCloudsMailServer {
    }
}

package dev.axonia.broker.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.axonia.broker.application.BrokerMessages;
import dev.axonia.communication.api.InAppEntryShape;

/** The message the broker sends when an SSO connection's credential is about to expire, and its panel entry. */
@Configuration(proxyBeanMethods = false)
public class SsoMessages {

    @Bean
    InAppEntryShape ssoCredentialExpiringEntry() {

        return new InAppEntryShape(BrokerMessages.SSO_CREDENTIAL_EXPIRING, "expiresOn", "connectionUrl");
    }
}

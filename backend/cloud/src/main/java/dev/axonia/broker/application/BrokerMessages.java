package dev.axonia.broker.application;

import dev.axonia.communication.api.MessageType;

/** The messages the broker sends. */
public final class BrokerMessages {

    public static final MessageType SSO_CREDENTIAL_EXPIRING = MessageType.of("sso_credential_expiring");

    private BrokerMessages() {
    }
}

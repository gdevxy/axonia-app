package dev.axonia.broker.application.port.out;

/** Outbound port for the one way in that is not an identity provider link. */
public interface PasswordCredentials {

    /**
     * Whether the account has a password today that nobody still has to replace: a temporary one was chosen by whoever
     * made the account. Throws when the identity provider does not answer.
     */
    boolean hasPassword(String subject);
}

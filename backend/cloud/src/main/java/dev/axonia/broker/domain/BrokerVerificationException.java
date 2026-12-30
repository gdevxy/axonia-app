package dev.axonia.broker.domain;

/**
 * Provisioning completed at the HTTP level but the connection cannot work: Keycloak accepted a mapper it will never
 * run, or the realm user profile discards an attribute the mappers import. Mapped to HTTP 502 by
 * {@link dev.axonia.broker.adapter.in.web.SsoExceptionHandler}; thrown inside the create/update transaction so the
 * connection never reaches ENABLED.
 */
public class BrokerVerificationException extends RuntimeException {

    public BrokerVerificationException(String detail) {
        super(detail);
    }
}

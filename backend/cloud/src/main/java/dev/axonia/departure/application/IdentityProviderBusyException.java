package dev.axonia.departure.application;

/** No step at the identity provider came free in time. The message says what stands and what to do. */
public class IdentityProviderBusyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public IdentityProviderBusyException(String message) {
        super(message);
    }
}

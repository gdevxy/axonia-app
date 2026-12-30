package dev.axonia.broker.domain;

/**
 * Thrown when a SAML or OIDC SSO metadata document is malformed, missing required elements, or fails XXE-safe parsing.
 * Maps to HTTP 400 at the controller layer.
 */
public class BadSsoMetadataException extends RuntimeException {

    public BadSsoMetadataException(String message) {
        super(message);
    }

    public BadSsoMetadataException(String message, Throwable cause) {
        super(message, cause);
    }
}

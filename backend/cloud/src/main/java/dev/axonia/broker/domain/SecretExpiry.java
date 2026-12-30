package dev.axonia.broker.domain;

/**
 * What axonia knows about when this connection's client secret stops working.
 *
 * <p>
 * Three states rather than a nullable date, because "never expires" and "nobody told axonia" are different facts that a
 * null would collapse. The first is a settled answer that needs no warning; the second is a gap the console has to
 * render as one.
 */
public enum SecretExpiry {

    /** A date was stated, and {@code oidcSecretExpiresAt} holds it. */
    DATED,

    /** The provider issues a secret that does not expire. Okta and Keycloak-as-IdP both do. */
    NEVER_EXPIRES,

    /**
     * Nothing has been stated: either the row predates this column, or a write replaced the secret without saying what
     * becomes of it. An absent column reads as this, so the read model never carries a null the console would have to
     * invent a sentence for.
     */
    UNKNOWN
}

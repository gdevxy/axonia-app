package dev.axonia.broker.domain;

/**
 * Which keys Keycloak validates a SAML connection's assertions against, recorded at the moment axonia hands it the
 * configuration.
 *
 * <p>
 * {@link #DESCRIPTOR_URL} means Keycloak downloads the certificates itself from the federation-metadata address axonia
 * derived, which for a Microsoft directory is Microsoft's own endpoint: the same footing an OIDC connection's discovery
 * keys stand on, and the only footing on which a tenant id riding on an assertion is Microsoft's word rather than the
 * administrator's. {@link #PASTED_CERTIFICATE} means the administrator supplied the certificate inside unsigned
 * metadata XML, so every assertion is validated against a key the same person chose.
 *
 * <p>
 * Stored on the row rather than derived from {@code metadata_confirmed_at}, because the two are not the same fact: the
 * daily sweep confirms a URL without touching Keycloak, so a connection whose first fetch failed keeps a pasted
 * certificate in Keycloak while the row later reports its URL confirmed. Null on an OIDC connection and on a DRAFT: a
 * DRAFT save hands Keycloak nothing and therefore changes no keys, so the row stops claiming a root rather than
 * asserting one that save did not put there.
 */
public enum SamlTrustRoot {

    DESCRIPTOR_URL, PASTED_CERTIFICATE;

    /**
     * Parses a value read back from {@code sso_connection.saml_trust_root}. An absent column means unrecorded, refused
     * rather than guessed, so unlike its {@code storedOrUnknown} siblings this returns null instead of a third constant
     * - no such constant exists here, because a DRAFT save hands Keycloak nothing and therefore changes no keys, and
     * there is no true thing to say about which keys a row nobody wrote one on rests on.
     */
    public static SamlTrustRoot storedOrNull(String stored) {

        return stored == null ? null : valueOf(stored);
    }

    /**
     * What {@code sso_connection.saml_trust_root} stores for {@code root} - its name, or null for an absent one - so
     * that the enum owns both directions of its storage form rather than leaving one of them to a caller.
     */
    public static String storedNameOf(SamlTrustRoot root) {

        return root == null ? null : root.name();
    }
}

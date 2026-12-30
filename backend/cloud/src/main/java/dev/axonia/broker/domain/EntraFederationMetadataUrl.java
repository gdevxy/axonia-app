package dev.axonia.broker.domain;

import java.util.regex.Pattern;

/**
 * Where Entra publishes an application's SAML federation metadata.
 *
 * <p>
 * Derived rather than accepted, and that is a security decision rather than a convenience. Keycloak, not axonia,
 * fetches this URL, from inside the private network, where {@code PublicAddresses} never sees the request. A URL an
 * administrator typed would therefore be a request-forgery surface with no guard in front of it, in exchange for a
 * field axonia can compute from two values the connection already holds.
 *
 * <p>
 * The app-scoped form is used rather than the tenant-wide one, on the same asymmetry {@link EntraIssuer}'s OIDC side
 * already meets at {@code discovery/v2.0/keys?appid=}: an application registration with its own signing key publishes
 * it only under {@code appid}, and the tenant-wide key set cannot verify that application's tokens.
 *
 * <p>
 * Whether the app-scoped document is <em>required</em> here, rather than merely narrower, was measured on 2026-09-07
 * against a throwaway app registration with SAML sign-on configured, and the answer is no: its app-scoped document
 * carried 3 signing certificates, the tenant-wide one carried 5, and all 3 appeared in both. For an application whose
 * signing certificate Entra minted, the tenant-wide document is therefore a superset and would validate that
 * application's assertions on its own.
 *
 * <p>
 * The app-scoped form is kept regardless, because the case that measurement could not reach is the one the OIDC
 * asymmetry is actually about: an application registration carrying a signing certificate the customer uploaded rather
 * than one Entra minted. The app-scoped document is correct whether or not the tenant-wide one is a superset; the
 * tenant-wide document is correct only for as long as it stays one. The cost of that choice is one field on the
 * console's Entra tile rather than a behaviour. See ADR-0040.
 *
 * <p>
 * Both identifiers are Entra GUIDs and are refused if they are not, because they are interpolated into a path and a
 * query. That check is the reason this class exists rather than a string concatenation at the call site: a directory or
 * application id that could escape its path segment is the whole request-forgery surface this design closes by deriving
 * the URL instead of accepting one.
 */
public final class EntraFederationMetadataUrl {

    private static final Pattern GUID = Pattern
            .compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final String TEMPLATE = "https://login.microsoftonline.com/%s/federationmetadata/2007-06/federationmetadata.xml?appid=%s";

    private EntraFederationMetadataUrl() {
    }

    public static String of(String directoryId, String applicationId) {

        return TEMPLATE.formatted(guid(directoryId, "directory"), guid(applicationId, "application"));
    }

    private static String guid(String value, String what) {

        if (value == null || !GUID.matcher(value).matches()) {
            throw new IllegalArgumentException("Entra " + what + " id is not a GUID");
        }
        return value;
    }
}

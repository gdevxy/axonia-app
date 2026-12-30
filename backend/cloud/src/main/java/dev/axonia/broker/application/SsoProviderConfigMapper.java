package dev.axonia.broker.application;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.util.StringUtils;

import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import dev.axonia.broker.domain.OidcIssuerSource;
import dev.axonia.broker.domain.PublicHttpsUrl;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.http.PublicAddresses;

/**
 * Maps a validated {@link SsoProviderConfig} into the flat key/value map expected by {@code IdentityBrokerAdmin}.
 *
 * <p>
 * What an OIDC connection's issuer is in the first place is settled one step earlier, by {@link OidcIssuerSource}: that
 * answer depends on the vendor, which nothing here and no field-level constraint on {@link SsoProviderConfig} can see.
 *
 * <p>
 * A SAML connection's metadata descriptor URL is settled one step earlier too, by {@link SamlMetadataUrlSource}, and
 * for the same reason: whether it is derived or supplied depends on the vendor. That step is also what fetches a
 * descriptor into {@code samlMetadataXml}, so the SAML branch below parses one document however the connection came by
 * it.
 */
public class SsoProviderConfigMapper {

    /**
     * The SAML <strong>1.1</strong> emailAddress NameID format, deliberately not the 2.0 one.
     *
     * <p>
     * Do not "correct" this to {@code urn:oasis:names:tc:SAML:2.0:nameid-format:emailAddress} for symmetry with the
     * other 2.0 URNs: Microsoft Entra accepts exactly four NameID policy formats and the SAML 2.0 emailAddress URN is
     * not one of them. Only the 1.1 URN works. Getting this wrong turns the username into a persistent NameID blob.
     */
    private static final String EMAIL_NAME_ID_FORMAT = "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress";

    // Stateless; no Spring dependencies - instantiated directly rather than injected.
    private final SamlMetadataParser samlMetadataParser = new SamlMetadataParser();

    /**
     * Parses protocol-specific fields from {@code config} into the flat key/value map expected by
     * {@code IdentityBrokerAdmin}. Calls {@link #validateProviderConfig} first to guarantee alignment.
     *
     * @param discovered
     *            what the provider's own discovery document declared, or null when nothing usable answered. Read only
     *            on OIDC; a SAML provider publishes no such document.
     */
    public Map<String, String> toBrokerConfig(SsoProtocol protocol, SsoProviderConfig config,
            OpenIdProvider discovered) {

        validateProviderConfig(protocol, config);
        return switch (protocol) {
            case SAML -> {
                var m = samlMetadataParser.parse(requireDocument(config));
                var c = new LinkedHashMap<String, String>();
                // The IdP's own entity id, which Keycloak validates the incoming assertion's Issuer against. It does
                // NOT go into "entityId": that key is OUR entity id (the realm URL) and is filled in by the adapter,
                // which is the only layer that knows the deployment's Keycloak base URL.
                c.put("idpEntityId", m.entityId());
                c.put("singleSignOnServiceUrl", m.ssoUrl());
                c.putAll(validatingKeysOf(config, m));
                // Every key below is one Keycloak defaults to a value that is wrong for brokering, so each must be
                // stated explicitly. Omitting them is what made enterprise SAML fail for the whole life of the
                // feature: no POST bindings (Entra AADSTS750032) and, worse, no signature validation at all.
                c.put("postBindingResponse", "true");
                c.put("postBindingAuthnRequest", "true");
                // Security-critical: without this Keycloak accepts an UNSIGNED assertion, so anyone who can POST to
                // the broker endpoint could assert any address in the customer's domain and be signed in as them.
                c.put("validateSignature", "true");
                c.put("wantAssertionsSigned", "true");
                c.put("principalType", "SUBJECT");
                c.put("nameIDPolicyFormat", EMAIL_NAME_ID_FORMAT);
                yield c;
            }
            case OIDC -> {
                var oidc = config.oidc();
                var m = new LinkedHashMap<String, String>();
                m.put("issuer", oidc.issuer());
                m.put("clientId", oidc.clientId());
                m.put("clientSecret", oidc.clientSecret());
                // "defaultScope" is Keycloak's key for an OIDC identity provider's scopes, confirmed against a
                // running realm rather than inferred: an identity provider carrying defaultScope "yes" sent
                // scope=openid+yes upstream. Two things follow. Keycloak prepends openid whatever this says, so
                // an omitted openid costs nothing; and everything past openid is what this map decides, so an
                // absent key asks for openid alone and leaves the email, display-name and picture importers in
                // KeycloakBrokerMappers with no claim to read. The console sends "openid email profile" for that
                // reason; a body written straight against the API and carrying no scopes still gets the narrow
                // request, which is a connection that signs people in as nobody in particular.
                if (oidc.scopes() != null && !oidc.scopes().isBlank()) {
                    m.put("defaultScope", oidc.scopes());
                }
                m.putAll(OidcBrokerEndpoints.of(discovered));
                yield m;
            }
        };
    }

    /**
     * Where a write says the customer's provider lives, kept on the connection row so the issuer check can be run again
     * later without asking the administrator to retype anything.
     *
     * <p>
     * Extracted here rather than picked back out of {@link #toBrokerConfig}'s result by key: that map's keys are
     * Keycloak's vocabulary and are free to change with it, while these two are facts about the customer's provider.
     * Call it only after {@code toBrokerConfig} has accepted the same config - the SAML branch re-parses a document
     * that has already been validated, and would throw on one that has not.
     */
    public ProviderAddress addressOf(SsoProtocol protocol, SsoProviderConfig config) {

        return switch (protocol) {
            case OIDC -> new ProviderAddress(config.oidc().issuer(), null);
            case SAML -> new ProviderAddress(null, samlMetadataParser.parse(config.samlMetadataXml()).ssoUrl());
        };
    }

    /** Exactly one of the two is ever set, chosen by the protocol. */
    public record ProviderAddress(String oidcIssuer, String samlSsoUrl) {
    }

    /**
     * A SAML connection whose metadata is not yet known by either route: no document pasted, and no descriptor URL that
     * axonia could turn into one. Its caller saves it as a DRAFT and never brokers it: there is no IdP to broker to,
     * and the tenant claim and group re-key are deferred to activation. A SAML request still carrying an OIDC block is
     * not a draft - it is a malformed body, and {@link #validateSamlConfig} is what rejects it, which is why this
     * predicate lives here beside that rejection rather than beside the caller that branches on it.
     *
     * <p>
     * <strong>Ask this of the config {@link SamlMetadataUrlSource} has already resolved, never of the raw
     * request.</strong> The question is whether there is a document to broker from, not whether the caller pasted one.
     * A descriptor URL that answered has a document by then and is not a draft. One that did not answer has neither an
     * {@code idpEntityId} nor a {@code singleSignOnServiceUrl} to hand Keycloak, so it cannot be brokered and is a
     * draft carrying its URL - which is what keeps a configuration write from failing because a customer's provider
     * happened to be down.
     */
    public static boolean isSamlDraft(SsoProtocol protocol, SsoProviderConfig config) {

        return protocol == SsoProtocol.SAML && config.oidc() == null && !StringUtils.hasText(config.samlMetadataXml());
    }

    /**
     * Enforces protocol↔config alignment promised by {@link SsoProviderConfig}'s javadoc. Throws
     * {@link ValidationException} (→ HTTP 400) on mismatch so callers never get an NPE/500.
     */
    private void validateProviderConfig(SsoProtocol protocol, SsoProviderConfig config) {

        switch (protocol) {
            case SAML -> validateSamlConfig(config);
            case OIDC -> {
                if (config.oidc() == null) {
                    throw new ValidationException("SSO_CONFIG_MISMATCH",
                            "OIDC protocol requires a non-null oidc block in providerConfig");
                }
                validateIssuer(config.oidc().issuer());
            }
        }
    }

    /**
     * The issuer is where a customer's users are sent to sign in, so it is a capability rather than a description.
     * axonia now dereferences it - {@code HttpOpenIdDiscovery} fetches the discovery document to decide whether the
     * provider answers at all - so this shape check is the first of two constraints rather than the only one.
     *
     * <p>
     * An absent issuer is refused here rather than by a {@code @NotBlank} on the record: which providers need one at
     * all is {@link OidcIssuerSource}'s question, and a config that arrives without one has skipped it. Refused with a
     * message naming the absence, not the shape - reporting a malformed URL for a value nobody sent points a caller at
     * the wrong field.
     *
     * <p>
     * A private address or an IPv4 literal in an unusual form is refused, and so is userinfo (no legitimate issuer
     * carries embedded credentials). The scheme comparison is case-insensitive, per RFC 3986.
     *
     * <p>
     * This runs once, on a write. {@code HttpOpenIdDiscovery} resolves the host again and refuses every non-public
     * address before a byte leaves, and both ask {@link PublicAddresses} the same question so the two cannot drift
     * apart.
     */
    private void validateIssuer(String issuer) {

        if (!StringUtils.hasText(issuer)) {
            throw new ValidationException("SSO_ISSUER_INVALID",
                    "The issuer is missing: an OIDC connection has to record where its provider lives.");
        }
        PublicHttpsUrl.require(issuer, "SSO_ISSUER_INVALID", "The issuer");
    }

    /**
     * A SAML config has to say where its metadata is, and either way of saying it counts: the document itself, or the
     * URL its provider publishes it at. Demanding the paste, as this once did, would refuse outright the connection
     * shape that lets a customer roll a signing certificate without touching axonia.
     */
    private void validateSamlConfig(SsoProviderConfig config) {

        if (!StringUtils.hasText(config.samlMetadataXml()) && !StringUtils.hasText(config.samlMetadataUrl())) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "SAML protocol requires either a non-blank samlMetadataXml or a samlMetadataUrl in providerConfig");
        }
        if (config.oidc() != null) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "SAML protocol must not include an oidc block in providerConfig");
        }
    }

    /**
     * The trust root this write puts under the connection. Public and static so {@code SsoConnectionService} records on
     * the row exactly what {@link #validatingKeysOf} is about to hand Keycloak, from the same input, with no second
     * spelling of the rule. Null for OIDC, which validates against discovery keys and has no SAML root at all.
     */
    public static SamlTrustRoot trustRootOf(SsoProtocol protocol, SsoProviderConfig config) {

        if (protocol != SsoProtocol.SAML) {
            return null;
        }
        return StringUtils.hasText(config.samlMetadataUrl())
                ? SamlTrustRoot.DESCRIPTOR_URL
                : SamlTrustRoot.PASTED_CERTIFICATE;
    }

    /**
     * Where Keycloak gets the certificates it validates an incoming assertion's signature against. One of two answers,
     * never both.
     *
     * <p>
     * A URL reaches here only when {@link SamlMetadataUrlSource} has confirmed it at least once - this write's own
     * fetch answered, or the row already carried a {@code metadata_confirmed_at} recorded against this same URL. That
     * is the whole meaning of {@code samlMetadataUrl} being set on a resolved config. Switching Keycloak over to an
     * address axonia has never reached would discard the certificates the connection does hold in exchange for one
     * nothing has ever contacted, and the connection would verify healthy while signing nobody in. Requiring the fetch
     * to answer on <em>this</em> write would be the mirror-image fault: the map below replaces Keycloak's configuration
     * wholesale, so an unrelated save during a ten-minute outage at the customer's endpoint would drop both keys and
     * end the rotation permanently. {@code SamlMetadataUrlSource#confirmedBefore} states why.
     *
     * <p>
     * A descriptor URL is handed over as {@code metadataDescriptorUrl} with {@code useMetadataDescriptorUrl} on, and
     * Keycloak then downloads and caches the validating certificates from it and refreshes them on its own schedule.
     * Measured against 26.7.3, the Admin API accepts a SAML provider carrying those two keys and no
     * {@code signingCertificate} at all. That is what makes a customer's certificate roll over with nobody touching
     * axonia, and it is why no sweep anywhere rewrites a certificate.
     *
     * <p>
     * Sending a static certificate alongside the URL is what is deliberately not done. Keycloak would ignore it, so the
     * row would go on asserting a certificate that decides nothing, and the next person to read the configuration would
     * be misled about which of the two is load bearing.
     */
    private static Map<String, String> validatingKeysOf(SsoProviderConfig config,
            SamlMetadataParser.SamlIdpMetadata metadata) {

        return switch (trustRootOf(SsoProtocol.SAML, config)) {
            case DESCRIPTOR_URL ->
                Map.of("metadataDescriptorUrl", config.samlMetadataUrl(), "useMetadataDescriptorUrl", "true");
            // Keycloak's own field help documents the comma-separated form: "Multiple certificates can be entered
            // separated by commas (,)". Handing over all of them is what makes the paste path work against a document
            // carrying fifteen.
            case PASTED_CERTIFICATE -> Map.of("signingCertificate", String.join(",", metadata.signingCertificates()));
        };
    }

    /**
     * A config naming only a descriptor URL is a valid SAML config - {@link #validateSamlConfig} accepts one - but it
     * is not yet a mappable one. Keycloak takes only certificates from that URL; {@code idpEntityId} and
     * {@code singleSignOnServiceUrl} still have to be written, and they come from a document.
     * {@link SamlMetadataUrlSource} is what fetches one, and a URL that answered nothing leaves the connection a DRAFT
     * rather than a brokered one, so arriving here without a document means that step was skipped. Stated rather than
     * left to the parser, which would meet a null and throw something that names nothing.
     */
    private static String requireDocument(SsoProviderConfig config) {

        if (!StringUtils.hasText(config.samlMetadataXml())) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "The SAML metadata at samlMetadataUrl has not been read yet, so this connection has no entity id "
                            + "and no sign-on destination to hand over.");
        }
        return config.samlMetadataXml();
    }

}

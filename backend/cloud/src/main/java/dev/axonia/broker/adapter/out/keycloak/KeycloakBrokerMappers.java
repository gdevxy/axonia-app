package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;

/**
 * The attribute mappers a brokered connection carries, and their reconciliation against Keycloak.
 *
 * <p>
 * Separated from {@link KeycloakIdentityBrokerAdapter} so that what a connection is supposed to import stays readable
 * next to the vendor quirks that decide it, rather than buried among identity-provider and organization plumbing.
 *
 * <p>
 * <strong>Reconciliation semantics:</strong> Keycloak treats a mapper's type as immutable, so mappers cannot simply be
 * PUT into place. Each upsert fetches the connection's current mappers and compares them against what provisioning
 * intends: a missing mapper is created, and a mapper whose type or config has drifted is deleted and recreated. This is
 * what heals a connection that was provisioned with a broken mapper type - the next upsert replaces it rather than
 * leaving it stuck. A 409 Conflict on mapper creation is tolerated as a benign race.
 */
class KeycloakBrokerMappers {

    private static final String SAML_ATTRIBUTE_MAPPER = "saml-user-attribute-idp-mapper";
    private static final String ENTRA_CLAIM_NAMESPACE = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/";
    private static final String ENTRA_GROUPS_CLAIM = "http://schemas.microsoft.com/ws/2008/06/identity/claims/groups";
    /** The directory id Entra puts on every SAML assertion, in its own namespace like the groups claim. */
    private static final String ENTRA_TENANT_ID_CLAIM = "http://schemas.microsoft.com/identity/claims/tenantid";

    /** The user attribute the directory id lands in, and the name the client protocol mapper reads it back under. */
    static final String ENTRA_TID_ATTRIBUTE = "entra_tid";

    static final String ENTRA_TID_MAPPER = "entra-tid-importer";

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakBrokerMappers(RestClient restClient, KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    /** OIDC attribute mappers read a token claim; SAML ones read an assertion attribute. Same intent, different key. */
    private static String sourceKey(SsoProtocol protocol) {
        return protocol == SsoProtocol.SAML ? "attribute.name" : "claim";
    }

    /**
     * The mappers provisioning intends every connection to carry: email, display name, group membership, (OIDC only)
     * picture, and for Entra the directory id the upstream token or assertion was issued for.
     *
     * <p>
     * Mapper types and config keys are protocol-aware. OIDC attribute mappers read a token claim; SAML ones read an
     * assertion attribute, which is a different config key for the same intent.
     *
     * <p>
     * The Entra directory id is imported under FORCE and is not decoration: {@link EntraTenantProof} compares it
     * against the {@code aadTenantId} an administrator typed, and that comparison is the only thing standing between a
     * typed tenant and Microsoft Graph reading it. FORCE so a connection repointed at a different directory writes the
     * new value at the member's next sign-in rather than leaving a stale one in place. It is added for both Entra
     * protocols; whether a SAML value counts depends on the trust root the row records, and {@link EntraTenantProof}
     * sets out why.
     */
    static List<MapperSpec> intendedMappers(SsoProtocol protocol, IdpProvider provider) {
        // Asks which vendor's claim URIs the assertion carries, not whether the vendor federates a Microsoft
        // directory: entraSamlMappers() exists for Entra's own schemas.microsoft.com / schemas.xmlsoap.org namespaces,
        // none of which are the tenant/consent/proof coordinates federatesMicrosoftDirectory() speaks to.
        if (protocol == SsoProtocol.SAML && provider == IdpProvider.ENTRA) {
            return entraSamlMappers();
        }
        var attrType = protocol == SsoProtocol.SAML
                ? "saml-user-attribute-idp-mapper"
                : "oidc-user-attribute-idp-mapper";
        var mappers = new ArrayList<>(List.of(
                new MapperSpec("email-importer", attrType,
                        Map.of("syncMode", "INHERIT", "user.attribute", "email", sourceKey(protocol), "email")),
                // FORCE, not INHERIT: a name changed at the provider should follow the member, and an
                // already-linked account backfills its displayName at next sign-in rather than needing a migration.
                new MapperSpec("display-name-importer", attrType,
                        Map.of("syncMode", "FORCE", "user.attribute", "displayName", sourceKey(protocol), "name")),
                // The IdP's asserted groups, imported verbatim into the multivalued groups user attribute. FORCE so
                // directory changes take effect at the member's next login.
                new MapperSpec("groups-importer", attrType,
                        Map.of("syncMode", "FORCE", "user.attribute", "groups", sourceKey(protocol), "groups"))));
        if (protocol != SsoProtocol.SAML) {
            // OIDC only: SAML IdPs rarely assert photos and the attribute name is not standardized.
            mappers.add(new MapperSpec("picture-importer", "oidc-user-attribute-idp-mapper",
                    Map.of("syncMode", "INHERIT", "user.attribute", "picture", "claim", "picture")));
        }
        if (provider.federatesMicrosoftDirectory()) {
            // The OIDC importer. Its SAML sibling lives in entraSamlMappers and is provisioned on every Entra SAML
            // connection whatever its trust root: EntraTenantProof is the one gate, on the write and on the read.
            mappers.add(new MapperSpec(ENTRA_TID_MAPPER, "oidc-user-attribute-idp-mapper",
                    Map.of("syncMode", "FORCE", "user.attribute", ENTRA_TID_ATTRIBUTE, "claim", "tid")));
        }
        return mappers;
    }

    /**
     * The mappers an Entra SAML connection needs, reading the claim URIs Entra emits by default, and, for Entra over
     * SAML, the directory id the assertion carries.
     *
     * <p>
     * Entra asserts fully-qualified claim types, never the short names a generic SAML IdP uses. Reading short names
     * matched nothing, so a customer had to delete each of Entra's default claims and re-add it with an empty namespace
     * - the fiddliest step in onboarding, and one whose failure mode is a <em>successful</em> login with an empty
     * profile, which reads as an axonia bug. With these mappers an Entra SAML application needs no claim edits at all.
     *
     * <p>
     * <strong>Why givenname/surname replace displayName here rather than joining it.</strong> Entra sends
     * {@code givenname} and {@code surname} by default but sends no display-name claim at all. Keycloak's SAML
     * {@code UserAttributeMapper} treats a custom attribute and a native field differently when the source claim is
     * absent: for a custom attribute such as {@code displayName} it computes an empty value list and calls
     * {@code setAttribute(attribute, [])}, wiping any stored value, whereas native {@code firstName} / {@code lastName}
     * / {@code email} go through {@code setIfNotEmptyAndDifferent}, which skips an empty list and leaves the existing
     * value untouched. Under FORCE that runs on every login. A FORCE {@code displayName} mapper reading a claim Entra
     * never sends would therefore blank the member's display name at each sign-in, so Entra imports the two native name
     * fields instead, which are safe under FORCE and are what Entra actually asserts.
     */
    private static List<MapperSpec> entraSamlMappers() {
        return List.of(
                new MapperSpec("email-importer", SAML_ATTRIBUTE_MAPPER,
                        Map.of("syncMode", "INHERIT", "user.attribute", "email", "attribute.name",
                                ENTRA_CLAIM_NAMESPACE + "emailaddress")),
                new MapperSpec("first-name-importer", SAML_ATTRIBUTE_MAPPER,
                        Map.of("syncMode", "FORCE", "user.attribute", "firstName", "attribute.name",
                                ENTRA_CLAIM_NAMESPACE + "givenname")),
                new MapperSpec("last-name-importer", SAML_ATTRIBUTE_MAPPER,
                        Map.of("syncMode", "FORCE", "user.attribute", "lastName", "attribute.name",
                                ENTRA_CLAIM_NAMESPACE + "surname")),
                // Entra emits group membership under its own namespace, not the ws-identity one used for names.
                new MapperSpec("groups-importer", SAML_ATTRIBUTE_MAPPER,
                        Map.of("syncMode", "FORCE", "user.attribute", "groups", "attribute.name", ENTRA_GROUPS_CLAIM)),
                // Into the same attribute the OIDC importer fills, so the one client protocol mapper emits it for both.
                // FORCE, as on OIDC: a repointed connection writes the new directory at the next sign-in, and an
                // assertion without the claim wipes the attribute, which for a tenant id is the right outcome. Whether
                // the value proves anything is EntraTenantProof's question, decided on the row's trust root.
                new MapperSpec(ENTRA_TID_MAPPER, SAML_ATTRIBUTE_MAPPER, Map.of("syncMode", "FORCE", "user.attribute",
                        ENTRA_TID_ATTRIBUTE, "attribute.name", ENTRA_TENANT_ID_CLAIM)));
    }

    /**
     * Reconciles the connection's mappers against what provisioning intends: absent mappers are created, mappers whose
     * type or config drifted are replaced (Keycloak treats the mapper type as immutable, so replace = delete + create).
     * This is how a connection provisioned with the old dead groups mapper heals on its next update.
     */
    void reconcile(String alias, SsoProtocol protocol, IdpProvider provider) {
        var existing = getMappers(alias);
        for (var intended : intendedMappers(protocol, provider)) {
            var current = existing.stream().filter(m -> intended.name().equals(m.name())).findFirst();
            if (current.isPresent() && intended.matchedBy(current.get())) {
                continue;
            }
            current.ifPresent(m -> deleteMapper(alias, m.id()));
            postMapper(alias, intended.body(alias));
        }
    }

    /**
     * Copies every mapper {@code fromAlias} carries onto {@code toAlias}.
     *
     * <p>
     * What a newly cloned provider needs, and the reason {@link KeycloakProviderReroute} can create one without knowing
     * the connection's protocol or vendor. {@link #reconcile} answers the same need from {@link #intendedMappers},
     * which takes both - a credential-less caller has neither, and asking it to guess would provision an Entra SAML
     * connection with the short claim names a generic one uses and import nothing at all.
     *
     * <p>
     * The source is the connection's own base alias, so this copies what that connection actually has rather than what
     * provisioning currently intends. A connection carrying a mapper set an older axonia wrote keeps it, on every
     * alias, until its next credentialed update reconciles them all together. That is the honest behaviour: a clone
     * that silently imported different attributes from its siblings would route the same people to two different
     * profiles.
     */
    void copyTo(String fromAlias, String toAlias) {
        for (var mapper : getMappers(fromAlias)) {
            postMapper(toAlias,
                    Map.of("name", mapper.name(), "identityProviderAlias", toAlias, "identityProviderMapper",
                            mapper.identityProviderMapper(), "config",
                            mapper.config() == null ? Map.of() : mapper.config()));
        }
    }

    List<IdpMapper> getMappers(String alias) {
        var mappers = restClient.get()
                .uri("/admin/realms/{realm}/identity-provider/instances/{alias}/mappers", props.realm(), alias)
                .retrieve().body(new ParameterizedTypeReference<List<IdpMapper>>() {
                });
        return mappers == null ? List.of() : mappers;
    }

    private void deleteMapper(String alias, String mapperId) {
        restClient.delete().uri("/admin/realms/{realm}/identity-provider/instances/{alias}/mappers/{id}", props.realm(),
                alias, mapperId).retrieve().toBodilessEntity();
    }

    /**
     * Posts a single attribute mapper.
     *
     * <p>
     * {@code 409 Conflict} is tolerated as success: reconciliation only posts for a mapper name that is either absent
     * or being replaced, so a 409 here means a concurrent upsert raced this one, not a stale duplicate.
     */
    private void postMapper(String alias, Map<String, Object> body) {
        restClient.post().uri("/admin/realms/{realm}/identity-provider/instances/{alias}/mappers", props.realm(), alias)
                .contentType(MediaType.APPLICATION_JSON).body(body).<Void>exchange((req, res) -> {
                    var status = res.getStatusCode();
                    if (status.is2xxSuccessful() || status == HttpStatus.CONFLICT) {
                        return null;
                    }
                    throw new RestClientException("POST mapper for " + alias + " failed: " + status);
                });
    }

    /**
     * What provisioning intends a mapper to be; compared against what Keycloak actually holds.
     *
     * <p>
     * Package-private (not {@code private}) so {@link KeycloakBrokerVerifier} can check the intended mappers against
     * what verification reads back from Keycloak.
     */
    record MapperSpec(String name, String type, Map<String, String> config) {

        Map<String, Object> body(String alias) {
            return Map.of("name", name, "identityProviderAlias", alias, "identityProviderMapper", type, "config",
                    config);
        }

        /**
         * True when Keycloak's current mapper already matches this intent. The check is a subset comparison on config
         * keys, not exact map equality: Keycloak echoes back extra keys it adds itself, and exact equality would flag
         * every mapper as drifted on every single upsert.
         */
        boolean matchedBy(IdpMapper current) {
            return type.equals(current.identityProviderMapper()) && config.entrySet().stream()
                    .allMatch(e -> current.config() != null && e.getValue().equals(current.config().get(e.getKey())));
        }
    }

    /**
     * The slice of Keycloak's IdentityProviderMapperRepresentation this adapter reads.
     *
     * <p>
     * Package-private (not {@code private}) so {@link KeycloakBrokerVerifier} can read the installed mappers.
     */
    record IdpMapper(String id, String name, String identityProviderMapper, Map<String, String> config) {
    }
}

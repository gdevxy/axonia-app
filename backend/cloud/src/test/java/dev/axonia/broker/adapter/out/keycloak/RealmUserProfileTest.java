package dev.axonia.broker.adapter.out.keycloak;

import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.axonia.RepositoryRoot;
import dev.axonia.broker.adapter.out.identity.BrokerSignIns;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The realm files carry the two halves of every attribute importer that live outside the product's own reconciliation,
 * and both fail silently when absent.
 *
 * <p>
 * The declarative user profile is the first: Keycloak discards an import into an attribute the profile does not
 * declare, and does so without an error. The {@code axonia-frontend} client's protocol mappers are the second: an
 * attribute that reaches the user but no mapper is simply never in the token, and the backend reads null forever. These
 * tests pin both against what {@link KeycloakBrokerMappers#intendedMappers} actually writes, so a new importer cannot
 * ship against a realm that silently drops it, and neither realm-side half can be deleted without a red build.
 */
class RealmUserProfileTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    static Stream<String> realms() {
        return Stream.of("backend/keycloak/axonia-dev-realm.json", "backend/keycloak/axonia-realm.json");
    }

    static Stream<Arguments> realmsAndMapperSets() {

        return realms().flatMap(realm -> Stream.of(SsoProtocol.values()).flatMap(
                protocol -> Stream.of(IdpProvider.values()).map(provider -> Arguments.of(realm, protocol, provider))));
    }

    @ParameterizedTest
    @MethodSource("realms")
    void declaresTheNativeNameFieldsEntraImports(String realm) {

        // when
        var declared = declaredAttributeNames(realm);

        // then
        assertThat(declared).contains("firstName", "lastName", "displayName");
    }

    @ParameterizedTest
    @MethodSource("realms")
    void declaresTheNameFieldsAsOptional(String realm) {

        // given - not every IdP asserts a given/family name; requiring them would break sign-in for the ones that don't
        var attributes = attributes(realm);

        // then
        assertThat(attribute(attributes, "firstName").has("required")).isFalse();
        assertThat(attribute(attributes, "lastName").has("required")).isFalse();
    }

    @ParameterizedTest
    @MethodSource("realmsAndMapperSets")
    void declaresEveryAttributeAnImporterWritesTo(String realm, SsoProtocol protocol, IdpProvider provider) {

        // given
        var declared = declaredAttributeNames(realm);

        // when
        var imported = KeycloakBrokerMappers.intendedMappers(protocol, provider).stream()
                .map(spec -> spec.config().get("user.attribute")).collect(Collectors.toSet());

        // then
        assertThat(declared).containsAll(imported);
    }

    /**
     * The {@code entra_tid} claim is what {@code EntraTenantProof} compares against the administrator's typed tenant,
     * so without this mapper no Entra directory is ever proved and Microsoft Graph stays off for every customer - with
     * nothing anywhere reporting it. The mapper must therefore read the attribute the ENTRA importer writes and emit it
     * into the access token under a name the backend reads.
     */
    @ParameterizedTest
    @MethodSource("realms")
    void emitsTheEntraDirectoryIdImporterWritesAsAnAccessTokenClaim(String realm) {

        // given - whatever attribute the Entra OIDC importer writes, rather than a name retyped here
        var imported = KeycloakBrokerMappers.intendedMappers(SsoProtocol.OIDC, IdpProvider.ENTRA).stream()
                .filter(spec -> KeycloakBrokerMappers.ENTRA_TID_MAPPER.equals(spec.name())).findFirst().orElseThrow()
                .config().get("user.attribute");

        // when
        var mapper = frontendProtocolMapper(realm, "entra-tid");

        // then
        assertThat(mapper.path("protocolMapper").asText()).isEqualTo("oidc-usermodel-attribute-mapper");
        assertThat(mapper.path("config").path("user.attribute").asText()).isEqualTo(imported);
        assertThat(mapper.path("config").path("claim.name").asText()).isEqualTo(BrokerSignIns.ENTRA_TID_CLAIM);
        assertThat(mapper.path("config").path("access.token.claim").asText()).isEqualTo("true");
    }

    private static JsonNode frontendProtocolMapper(String realm, String name) {

        try {
            var root = MAPPER.readTree(Files.readString(RepositoryRoot.file(realm)));
            for (var client : root.path("clients")) {
                if (!"axonia-frontend".equals(client.path("clientId").asText())) {
                    continue;
                }
                for (var mapper : client.path("protocolMappers")) {
                    if (name.equals(mapper.path("name").asText())) {
                        return mapper;
                    }
                }
            }
        } catch (Exception e) {
            throw new AssertionError("cannot read clients of " + realm, e);
        }
        throw new AssertionError("no '" + name + "' protocol mapper on axonia-frontend in " + realm);
    }

    private static Set<String> declaredAttributeNames(String realm) {

        var names = new LinkedHashSet<String>();
        attributes(realm).forEach(attribute -> names.add(attribute.path("name").asText()));
        return names;
    }

    private static JsonNode attribute(JsonNode attributes, String name) {

        for (var attribute : attributes) {
            if (name.equals(attribute.path("name").asText())) {
                return attribute;
            }
        }
        throw new AssertionError("no attribute named " + name + " is declared");
    }

    private static JsonNode attributes(String realm) {

        try {
            var root = MAPPER.readTree(Files.readString(RepositoryRoot.file(realm)));
            var config = root.path("components").path("org.keycloak.userprofile.UserProfileProvider").get(0)
                    .path("config").path("kc.user.profile.config").get(0).asText();
            return MAPPER.readTree(config).path("attributes");
        } catch (Exception e) {
            throw new AssertionError("cannot read user profile of " + realm, e);
        }
    }
}

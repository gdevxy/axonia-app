package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a connection asserts is settled by its provider, whichever importers the connection carries and whatever they
 * say, measured on the Keycloak production runs.
 */
@Tag("integration")
class ConnectionImporterTest {

    private static final String GROUP = "importer-group";

    private static KeycloakRealm realm;

    @BeforeAll
    static void open() {

        realm = new KeycloakRealm();
        realm.organization("importer-organization");
        realm.upstreamGroup(GROUP);
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {
        realm.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"OIDC", "SAML"})
    void aConnectionWithoutImportersSettlesTheAddressAllTheSame(String protocol) {

        // given
        var alias = "importer-none-" + protocol.toLowerCase(Locale.ROOT);
        connect(protocol, alias);
        if ("SAML".equals(protocol)) {
            realm.nameSamlSubjectsByAddress(alias);
        }
        var unproven = alias + "@unproven.example";
        var proven = alias + "@" + alias + ".example";
        realm.prove(alias + ".example", alias);
        realm.upstreamPerson(unproven, unproven);
        realm.upstreamPerson(proven, proven);

        // when
        var withoutAnAddress = signIn(alias, unproven).get("sub").asString();
        var withAnAddress = signIn(alias, proven).get("sub").asString();

        // then
        assertThat(addressOf(withoutAnAddress)).isEmpty();
        assertThat(realm.account(withoutAnAddress).path("username").asString()).doesNotContain("@");
        assertThat(addressOf(withAnAddress)).isEqualTo(proven);
    }

    @ParameterizedTest
    @CsvSource({"OIDC,FORCE", "OIDC,INHERIT", "OIDC,LEGACY", "SAML,FORCE", "SAML,INHERIT", "SAML,LEGACY"})
    void anOutdatedImporterLeavesTheAccountToTheProvider(String protocol, String syncMode) {

        // given
        var alias = "importer-" + protocol.toLowerCase(Locale.ROOT) + "-" + syncMode.toLowerCase(Locale.ROOT);
        connect(protocol, alias);
        importers(protocol, alias, syncMode);
        var address = alias + "@unproven.example";
        realm.upstreamPerson(address, address, "/" + GROUP);

        // when
        signIn(alias, address);
        var again = signIn(alias, address);

        // then
        assertThat(addressOf(again.get("sub").asString())).isEmpty();
        assertThat(groupsIn(again)).containsExactly(alias + ":" + GROUP);
    }

    private static void connect(String protocol, String alias) {

        if ("SAML".equals(protocol)) {
            realm.samlConnectionWithoutImporters(alias, alias);
        } else {
            realm.oidcConnectionWithoutImporters(alias, alias);
        }
        realm.linkToTheOrganization(alias);
    }

    private static void importers(String protocol, String alias, String syncMode) {

        if ("SAML".equals(protocol)) {
            realm.samlImporters(alias, syncMode);
        } else {
            realm.oidcImporters(alias, syncMode);
        }
    }

    private static List<String> groupsIn(JsonNode token) {
        return token.path("groups").valueStream().map(JsonNode::asString).toList();
    }

    private static String addressOf(String subject) {
        return realm.account(subject).path("email").asString("");
    }

    private static JsonNode signIn(String alias, String username) {

        try (var browser = new KeycloakBrowser()) {
            var token = browser.signIn(alias, username);
            realm.removeWhenDone(token.get("sub").asString());
            return token;
        }
    }
}

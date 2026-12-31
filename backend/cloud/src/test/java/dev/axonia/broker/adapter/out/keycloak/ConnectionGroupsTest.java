package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every group in the {@code groups} claim names the connection that asserted it, and a sign-in rewrites its own
 * connection's groups only, measured on the Keycloak production runs.
 */
@Tag("integration")
class ConnectionGroupsTest {

    private static final String OIDC = "groups-oidc";
    private static final String OIDC_SIBLING = "groups-oidc--second";
    private static final String SAML = "groups-saml";
    private static final String OTHER = "groups-other";
    private static final String FIRST_GROUP = "provenance-first";
    private static final String SECOND_GROUP = "provenance-second";

    private static KeycloakRealm realm;
    private static String secondGroup;

    @BeforeAll
    static void connect() {

        realm = new KeycloakRealm();
        realm.oidcConnection(OIDC, "groups-oidc-connection");
        realm.oidcConnection(OIDC_SIBLING, "groups-oidc-connection");
        realm.samlConnection(SAML, "groups-saml-connection");
        realm.oidcConnection(OTHER, "groups-other-connection");
        realm.organization("groups-organization", OIDC, OIDC_SIBLING, SAML, OTHER);
        realm.upstreamGroup(FIRST_GROUP);
        secondGroup = realm.upstreamGroup(SECOND_GROUP);
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {
        realm.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {OIDC, SAML})
    void aGroupNamesTheConnectionThatAssertedIt(String alias) {

        // given
        var username = "member-of-" + alias;
        var person = realm.upstreamPerson(username, username + "@groups.example", "/" + FIRST_GROUP);

        // when
        var first = signIn(alias, username);
        var again = signIn(alias, username);
        realm.leaveUpstreamGroups(person);
        var afterLeaving = signIn(alias, username);

        // then
        assertThat(groupsIn(first)).containsExactly(alias + ":" + FIRST_GROUP);
        assertThat(groupsIn(again)).containsExactly(alias + ":" + FIRST_GROUP);
        assertThat(groupsIn(afterLeaving)).isEmpty();
    }

    @Test
    void aSignInReplacesTheGroupsOfItsOwnConnectionOnly() {

        // given
        var username = "member-of-both";
        var person = realm.upstreamPerson(username, username + "@groups.example", "/" + FIRST_GROUP);
        var subject = signIn(OIDC, username).get("sub").asString();
        realm.link(subject, OTHER, person);
        realm.joinUpstreamGroup(person, secondGroup);

        // when
        var throughTheOther = signIn(OTHER, username);
        realm.leaveUpstreamGroups(person);
        var throughTheFirst = signIn(OIDC, username);

        // then
        assertThat(groupsIn(throughTheOther)).containsExactlyInAnyOrder(OIDC + ":" + FIRST_GROUP,
                OTHER + ":" + FIRST_GROUP, OTHER + ":" + SECOND_GROUP);
        assertThat(groupsIn(throughTheFirst)).containsExactlyInAnyOrder(OTHER + ":" + FIRST_GROUP,
                OTHER + ":" + SECOND_GROUP);
    }

    @Test
    void theAliasesOfOneConnectionSpeakForTheSameGroups() {

        // given
        var username = "member-on-both-aliases";
        var person = realm.upstreamPerson(username, username + "@groups.example", "/" + FIRST_GROUP);
        signIn(OIDC, username);
        realm.leaveUpstreamGroups(person);
        realm.joinUpstreamGroup(person, secondGroup);

        // when
        var throughTheSibling = signIn(OIDC_SIBLING, username);

        // then
        assertThat(groupsIn(throughTheSibling)).containsExactly(OIDC_SIBLING + ":" + SECOND_GROUP);
    }

    private static List<String> groupsIn(JsonNode token) {
        return token.path("groups").valueStream().map(JsonNode::asString).toList();
    }

    private static JsonNode signIn(String alias, String username) {

        try (var browser = new KeycloakBrowser()) {
            var token = browser.signIn(alias, username);
            realm.removeWhenDone(token.get("sub").asString());
            return token;
        }
    }
}

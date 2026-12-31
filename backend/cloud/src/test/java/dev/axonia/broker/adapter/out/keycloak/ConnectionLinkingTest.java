package dev.axonia.broker.adapter.out.keycloak;

import java.util.Map;

import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A provider is linked to an account by a first sign-in through it and by nothing else, and a connection changes only
 * an address it supplied, measured on the Keycloak production runs.
 */
@Tag("integration")
class ConnectionLinkingTest {

    private static final String SOCIAL = "linking-social";
    private static final String OTHER_SOCIAL = "linking-other-social";
    private static final String CONNECTION = "linking-connection";
    private static final String DOMAIN = "linking.example";

    private static KeycloakRealm realm;

    @BeforeAll
    static void connect() {

        realm = new KeycloakRealm();
        realm.socialProvider(SOCIAL);
        realm.socialProvider(OTHER_SOCIAL);
        realm.oidcConnection(CONNECTION, CONNECTION);
        realm.organization("linking-organization", CONNECTION);
        realm.prove(DOMAIN, CONNECTION);
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {
        realm.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {CONNECTION, OTHER_SOCIAL})
    void theLinkingActionLinksNothing(String provider) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var subject = signedInWithSocial(browser, "action-" + provider);
            browser.signOutAtTheProvider();

            // when
            answerTheAction(browser, browser.startAction("idp_link:" + provider), provider, "action-" + provider);

            // then
            assertThat(browser.landed()).isTrue();
            assertThat(realm.providersLinkedTo(subject)).containsExactly(SOCIAL);
        }
    }

    @ParameterizedTest
    @CsvSource({CONNECTION + "," + SOCIAL, SOCIAL + "," + CONNECTION, SOCIAL + "," + OTHER_SOCIAL})
    void aSignInThatAsksForTheActionLinksOnlyWhatItSignsInWith(String through, String asked) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var name = "asking-" + through + "-" + asked;
            realm.upstreamPerson(name, name + "@" + DOMAIN);

            // when
            var next = browser.arriveAskingForAction(through, name, "idp_link:" + asked);
            browser.signOutAtTheProvider();
            answerTheAction(browser, next, asked, name);

            // then
            assertThat(realm.providersLinkedTo(kept(browser.token()))).containsExactly(through);
        }
    }

    /** Keycloak's own switch for its older way of linking is off, and the action above is what replaces it. */
    @ParameterizedTest
    @ValueSource(strings = {CONNECTION, OTHER_SOCIAL})
    void theAccountApiAndTheOlderAddressOfferNoLink(String provider) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var subject = signedInWithSocial(browser, "api-" + provider);

            // when
            var older = browser.askTheBrokerToLink(provider);
            var answer = browser.askTheAccountApiToLink(provider);

            // then
            assertThat(older).isEqualTo(400);
            assertThat(answer.statusCode()).isEqualTo(404);
            assertThat(realm.providersLinkedTo(subject)).containsExactly(SOCIAL);
        }
    }

    @Test
    void anAddressAnotherProviderSuppliedStays() {

        // given
        var person = realm.upstreamPerson("supplied-by-social", "supplied-by-social@elsewhere.example");
        var subject = signIn(SOCIAL, "supplied-by-social");
        realm.link(subject, CONNECTION, person);

        // when
        realm.moveUpstream(person, "supplied-by-social@" + DOMAIN);
        var again = signIn(CONNECTION, "supplied-by-social");
        var oncemore = signIn(CONNECTION, "supplied-by-social");

        // then
        assertThat(again).isEqualTo(subject).isEqualTo(oncemore);
        assertThat(realm.account(subject).path("email").asString()).isEqualTo("supplied-by-social@elsewhere.example");
    }

    @Test
    void anAddressBothSuppliedStaysWithTheAccount() {

        // given
        var person = realm.upstreamPerson("supplied-by-both", "supplied-by-both@" + DOMAIN);
        var subject = signIn(SOCIAL, "supplied-by-both");
        realm.link(subject, CONNECTION, person);
        signIn(CONNECTION, "supplied-by-both");

        // when
        realm.moveUpstream(person, "renamed-by-both@" + DOMAIN);
        signIn(CONNECTION, "supplied-by-both");

        // then
        assertThat(realm.account(subject).path("email").asString()).isEqualTo("supplied-by-both@" + DOMAIN);
    }

    @Test
    void anAddressTheConnectionSuppliedFollowsIt() {

        // given
        var person = realm.upstreamPerson("supplied-by-connection", "before@" + DOMAIN);
        var subject = signIn(CONNECTION, "supplied-by-connection");

        // when
        realm.moveUpstream(person, "after@" + DOMAIN);
        signIn(CONNECTION, "supplied-by-connection");

        // then
        assertThat(realm.account(subject).path("email").asString()).isEqualTo("after@" + DOMAIN);
    }

    /** Goes through with the action as far as Keycloak offers it, as somebody else at the provider. */
    private static void answerTheAction(KeycloakBrowser browser, HtmlPage asked, String provider, String person) {

        if (browser.landed()) {
            return;
        }
        var username = person + "-second";
        realm.upstreamPerson(username, username + "@" + DOMAIN);
        var next = browser.submit(asked, Map.of());
        if (KeycloakBrowser.asksForASignInAtTheProvider(next)) {
            browser.signInAtTheProvider(next, provider, username);
        }
    }

    private static String signedInWithSocial(KeycloakBrowser browser, String name) {

        realm.upstreamPerson(name, name + "@elsewhere.example");
        return kept(browser.signIn(SOCIAL, name));
    }

    private static String signIn(String alias, String username) {

        try (var browser = new KeycloakBrowser()) {
            return kept(browser.signIn(alias, username));
        }
    }

    private static String kept(JsonNode token) {

        var subject = token.get("sub").asString();
        realm.removeWhenDone(subject);
        return subject;
    }
}

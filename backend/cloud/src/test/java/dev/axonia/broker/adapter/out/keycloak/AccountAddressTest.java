package dev.axonia.broker.adapter.out.keycloak;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An account's address comes from a provider or an administrator and is never typed by the person, whatever way in they
 * have left, measured on the Keycloak production runs.
 */
@Tag("integration")
class AccountAddressTest {

    private static final String SOCIAL = "typed-social";
    private static final String CONNECTION = "typed-connection";

    /** Every page and API on which Keycloak lets a person change their own account: opened first, then saved. */
    enum Place {
        PROFILE_PAGE {
            @Override
            Consumer<Map<String, String>> open(KeycloakBrowser browser) {
                return onThePageOf(browser, "UPDATE_PROFILE");
            }
        },
        ADDRESS_PAGE {
            @Override
            Consumer<Map<String, String>> open(KeycloakBrowser browser) {
                return onThePageOf(browser, "UPDATE_EMAIL");
            }
        },
        ACCOUNT_API {
            @Override
            Consumer<Map<String, String>> open(KeycloakBrowser browser) {

                var token = browser.openAccountConsole();
                return fields -> browser.saveInAccountConsole(token, fields);
            }
        };

        abstract Consumer<Map<String, String>> open(KeycloakBrowser browser);

        /** Nothing to save when Keycloak skips the page. */
        private static Consumer<Map<String, String>> onThePageOf(KeycloakBrowser browser, String action) {

            var page = browser.startAction(action);
            assertThat(page.getElementById("kc-form-login")).as("signed out: %s", page.asNormalizedText()).isNull();
            var skipped = browser.landed();
            return fields -> {
                if (!skipped) {
                    browser.submit(page, fields);
                }
            };
        }
    }

    private static KeycloakRealm realm;

    @BeforeAll
    static void connect() {

        realm = new KeycloakRealm();
        realm.offerTheAddressPage(true);
        realm.socialProvider(SOCIAL);
        realm.oidcConnection(CONNECTION, CONNECTION);
        realm.organization("typed-organization", CONNECTION);
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {

        realm.offerTheAddressPage(false);
        realm.close();
    }

    @ParameterizedTest
    @EnumSource
    void somebodyAProviderSignsInKeepsTheAddressItGave(Place place) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var address = "linked-" + tag(place) + "@typed.example";
            realm.upstreamPerson(address, address);
            var subject = signIn(browser, SOCIAL, address);

            // when
            place.open(browser).accept(typedOver(subject));

            // then
            assertThat(addressOf(subject)).isEqualTo(address);
        }
    }

    @ParameterizedTest
    @EnumSource
    void somebodyWhoseConnectionIsDeletedStaysWithoutAnAddress(Place place) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var alias = "typed-deleted-" + tag(place);
            realm.oidcConnection(alias, alias);
            realm.linkToTheOrganization(alias);
            var address = "deleted-" + tag(place) + "@typed.example";
            realm.upstreamPerson(address, address);
            var subject = signIn(browser, alias, address);

            var save = place.open(browser);

            // when
            realm.deleteProvider(alias);
            save.accept(typedOver(subject));

            // then
            assertThat(addressOf(subject)).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource
    void somebodyLeftWithAPasswordStaysWithoutAnAddress(Place place) {

        try (var browser = new KeycloakBrowser()) {
            // given
            var address = "password-" + tag(place) + "@typed.example";
            realm.upstreamPerson(address, address);
            var subject = signIn(browser, CONNECTION, address);
            realm.givePassword(subject);
            realm.unlink(subject, CONNECTION);

            // when
            place.open(browser).accept(typedOver(subject));

            // then
            assertThat(addressOf(subject)).isEmpty();
        }
    }

    @Test
    void somebodyWithAPasswordAndNoAddressIsNotAskedForOne() {

        try (var browser = new KeycloakBrowser()) {
            // given
            var address = "asked@typed.example";
            realm.upstreamPerson(address, address);
            var subject = signIn(browser, CONNECTION, address);
            realm.givePassword(subject);
            realm.unlink(subject, CONNECTION);

            // when
            try (var later = new KeycloakBrowser()) {
                var page = later.arriveWithPassword(usernameOf(subject));

                // then
                assertThat(later.landed()).as(page.asNormalizedText()).isTrue();
            }
        }
    }

    @Test
    void aLocalUserSignsInWithTheirPassword() {

        try (var browser = new KeycloakBrowser()) {
            // when
            var page = browser.arriveWithPassword("alice");

            // then
            assertThat(browser.landed()).as(page.asNormalizedText()).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"unproven.example", "review.example"})
    void anAddressTypedOnTheProfileReviewIsNotStored(String domain) {

        // given - a name too long for the profile is what makes Keycloak show the page
        var alias = "typed-review-" + domain.replace('.', '-');
        realm.oidcConnection(alias, alias);
        realm.linkToTheOrganization(alias);
        realm.prove("review.example", alias);
        realm.hardcode(alias, "displayName", "x".repeat(300));
        var address = "review@" + domain;
        realm.upstreamPerson(address, address);

        // when
        var subject = reviewedWithATypedAddress(alias, address);

        // then
        assertThat(addressOf(subject)).isEqualTo("review.example".equals(domain) ? address : "");
        assertThat(usernameOf(subject)).doesNotStartWith("typed-over-");
    }

    @Test
    void anAddressTypedOnTheProfileReviewOfASocialArrivalIsNotStored() {

        // given
        var alias = "typed-review-social";
        realm.socialProvider(alias);
        realm.hardcode(alias, "displayName", "x".repeat(300));
        var address = "review-social@typed.example";
        realm.upstreamPerson(address, address);

        // when
        var subject = reviewedWithATypedAddress(alias, address);

        // then
        assertThat(addressOf(subject)).isEqualTo(address);
        assertThat(usernameOf(subject)).doesNotStartWith("typed-over-");
    }

    @Test
    void aSocialArrivalWithoutAnAddressGoesStraightIn() {

        try (var browser = new KeycloakBrowser()) {
            // given
            realm.upstreamPerson("social-without", null);

            // when
            var page = browser.arrive(SOCIAL, "social-without");

            // then
            assertThat(browser.landed()).as(page.asNormalizedText()).isTrue();
            var subject = kept(browser.token());
            assertThat(addressOf(subject)).isEmpty();
            assertThat(usernameOf(subject)).isEqualTo("social-without");
        }
    }

    @Test
    void aSocialArrivalKeepsItsAddressAndItsName() {

        try (var browser = new KeycloakBrowser()) {
            // given
            realm.upstreamPerson("social-plain", "social-plain@typed.example");

            // when
            var subject = signIn(browser, SOCIAL, "social-plain");

            // then
            assertThat(addressOf(subject)).isEqualTo("social-plain@typed.example");
            assertThat(realm.account(subject).path("emailVerified").asBoolean()).isTrue();
            assertThat(usernameOf(subject)).isEqualTo("social-plain");
            assertThat(realm.linkName(subject, SOCIAL)).isEqualTo("social-plain");
        }
    }

    private static String reviewedWithATypedAddress(String alias, String username) {

        try (var browser = new KeycloakBrowser()) {
            var typed = typedAddress();
            var review = browser.arrive(alias, username);
            assertThat(browser.landed()).isFalse();
            assertThat(review.getElementsByName("displayName")).as(review.asNormalizedText()).isNotEmpty();
            browser.submit(review, Map.of("displayName", "Probe", "email", typed, "username", typed));
            assertThat(review.getElementsByName("email")).isEmpty();
            return kept(browser.token());
        }
    }

    private static Map<String, String> typedOver(String subject) {
        return Map.of("username", usernameOf(subject), "displayName", "Probe", "email", typedAddress());
    }

    /** A new one each time, so that no test's leftovers can be why it is refused. */
    private static String typedAddress() {
        return "typed-over-" + UUID.randomUUID() + "@elsewhere.example";
    }

    private static String tag(Place place) {
        return place.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String addressOf(String subject) {
        return realm.account(subject).path("email").asString("");
    }

    private static String usernameOf(String subject) {
        return realm.account(subject).path("username").asString();
    }

    private static String signIn(KeycloakBrowser browser, String alias, String username) {

        return kept(browser.signIn(alias, username));
    }

    private static String kept(JsonNode token) {

        var subject = token.get("sub").asString();
        realm.removeWhenDone(subject);
        return subject;
    }
}

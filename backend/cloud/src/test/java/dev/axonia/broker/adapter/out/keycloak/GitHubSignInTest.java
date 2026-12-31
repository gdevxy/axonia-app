package dev.axonia.broker.adapter.out.keycloak;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Somebody signing in with GitHub holds an address GitHub verified, and an account named after GitHub's id for them,
 * measured on the Keycloak production runs against a stubbed GitHub.
 */
@Tag("integration")
class GitHubSignInTest {

    private static final String GITHUB = "github-stub";

    private static KeycloakRealm realm;
    private static GitHubStub github;

    @BeforeAll
    static void connect() {

        realm = new KeycloakRealm();
        github = new GitHubStub();
        realm.githubProvider(GITHUB, github.url());
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {

        realm.close();
        github.close();
    }

    @Test
    void aVerifiedPublicAddressIsKept() {

        github.person(101, "public-verified", "Ada", "ada@public.example");
        github.addressesOf("public-verified", "ada@primary.example:true:true", "ada@public.example:false:true");

        assertThat(addressAfterSigningIn()).isEqualTo("ada@public.example");
    }

    @Test
    void anUnverifiedPublicAddressGivesWayToTheVerifiedPrimary() {

        github.person(102, "public-unverified", "Bea", "bea@public.example");
        github.addressesOf("public-unverified", "bea@public.example:false:false", "bea@primary.example:true:true");

        assertThat(addressAfterSigningIn()).isEqualTo("bea@primary.example");
    }

    @Test
    void somebodyWithoutAVerifiedAddressSignsInWithoutOne() {

        github.person(103, "none-verified", "Cleo", null);
        github.addressesOf("none-verified", "cleo@primary.example:true:false");

        assertThat(addressAfterSigningIn()).isEmpty();
    }

    @Test
    void anAddressAnotherAccountHoldsStaysThereUntilGitHubVerifiedIt() {

        var holder = realm.accountHolding("dora-first", "dora@held.example");
        github.person(104, "holds-nothing", "Dora", "dora@held.example");
        github.addressesOf("holds-nothing", "dora@held.example:true:false");

        var subject = signIn();

        assertThat(subject).isNotEqualTo(holder);
        assertThat(realm.providersLinkedTo(holder)).isEmpty();
    }

    @Test
    void anUnreadableListLeavesTheAddressToALaterSignIn() {

        // given
        github.person(105, "unreadable", "Eve", "eve@public.example");
        github.addressesOf("unreadable");

        // when
        var subject = signIn();
        var before = addressOf(subject);
        github.addressesOf("unreadable", "eve@public.example:true:true");
        var again = signIn();

        // then
        assertThat(before).isEmpty();
        assertThat(again).isEqualTo(subject);
        assertThat(addressOf(subject)).isEqualTo("eve@public.example");
    }

    @Test
    void anAccountThatExistsKeepsItsAddressAndItsLink() {

        // given
        github.person(106, "existing", "Finn", "finn@public.example");
        github.addressesOf("existing", "finn@public.example:true:true");
        var subject = signIn();

        // when
        github.addressesOf("existing", "finn@public.example:true:false");
        var again = signIn();

        // then
        assertThat(again).isEqualTo(subject);
        assertThat(addressOf(subject)).isEqualTo("finn@public.example");
        assertThat(realm.providersLinkedTo(subject)).containsExactly(GITHUB);
    }

    @Test
    void aLoginSomebodyElseIsNamedByIsNoObstacle() {

        // given
        var other = realm.accountHolding("taken", "somebody@else.example");
        github.person(107, "taken", null, null);
        github.addressesOf("taken", "gil@primary.example:true:true");

        // when
        JsonNode token;
        try (var browser = new KeycloakBrowser()) {
            token = browser.signInAtGitHub(GITHUB);
        }

        // then
        var subject = kept(token);
        assertThat(subject).isNotEqualTo(other);
        assertThat(realm.account(subject).path("username").asString()).isEqualTo(GITHUB + ".107");
        assertThat(token.path("name").asString()).isEqualTo("taken");
    }

    private static String addressAfterSigningIn() {
        return addressOf(signIn());
    }

    private static String addressOf(String subject) {
        return realm.account(subject).path("email").asString("");
    }

    private static String signIn() {

        try (var browser = new KeycloakBrowser()) {
            return kept(browser.signInAtGitHub(GITHUB));
        }
    }

    private static String kept(JsonNode token) {

        var subject = token.get("sub").asString();
        realm.removeWhenDone(subject);
        return subject;
    }
}

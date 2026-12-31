package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An address a connection asserts counts only on a proven domain of that connection's Organization, measured on the
 * Keycloak production runs. Everybody else signs in all the same, on an account without an address.
 */
@Tag("integration")
class ConnectionAddressTest {

    private static final String SOCIAL = "address-social";

    enum Protocol {
        OIDC, SAML;

        String alias() {
            return "address-" + tag();
        }

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }

        String person(String name, String domain) {
            return name + "-" + tag() + "@" + domain;
        }
    }

    private static KeycloakRealm realm;

    @BeforeAll
    static void connectOneOrganizationOverBothProtocols() {

        realm = new KeycloakRealm();
        realm.socialProvider(SOCIAL);
        realm.oidcConnection(Protocol.OIDC.alias(), "address-oidc-connection");
        realm.samlConnection(Protocol.SAML.alias(), "address-saml-connection");
        realm.organization("address-organization", Protocol.OIDC.alias(), Protocol.SAML.alias());
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {
        realm.close();
    }

    @ParameterizedTest
    @EnumSource
    void anAddressOnAnUnprovenDomainStaysOffTheAccountAndWithItsHolder(Protocol protocol) {

        // given
        var address = protocol.person("bob", "unproven.example");
        realm.upstreamPerson(address, address);

        // when
        var throughTheConnection = signIn(protocol.alias(), address);
        var throughSocial = signIn(SOCIAL, address);

        // then
        assertThat(realm.account(throughTheConnection).path("email").asString("")).isEmpty();
        assertThat(realm.account(throughTheConnection).path("username").asString()).doesNotContain("@");
        assertThat(throughSocial).isNotEqualTo(throughTheConnection);
        assertThat(realm.account(throughSocial).path("email").asString()).isEqualTo(address);
    }

    @ParameterizedTest
    @EnumSource
    void aSignInNameThatIsAnAddressStaysWithItsHolderToo(Protocol protocol) {

        // given
        var address = protocol.person("nameonly", "unproven.example");
        realm.upstreamPerson(address, null);
        var throughTheConnection = signIn(protocol.alias(), address);

        // when
        realm.accountHolding(protocol.person("holder", "elsewhere.example"), address);

        // then
        assertThat(realm.account(throughTheConnection).path("username").asString()).doesNotContain("@");
        assertThat(signIn(protocol.alias(), address)).isEqualTo(throughTheConnection);
    }

    @ParameterizedTest
    @EnumSource
    void aLaterSignInLeavesAnUnprovenAddressOffTheAccountAsWell(Protocol protocol) {

        // given
        var address = protocol.person("again", "unproven.example");
        realm.upstreamPerson(address, address);
        var subject = signIn(protocol.alias(), address);

        // when
        var again = signIn(protocol.alias(), address);

        // then
        assertThat(again).isEqualTo(subject);
        assertThat(realm.account(subject).path("email").asString("")).isEmpty();
    }

    /** Its own Organization still recognises the person by it, wherever its directory listed them. */
    @ParameterizedTest
    @EnumSource
    void theConnectionsLinkCarriesTheAddressItAssertsAndFollowsIt(Protocol protocol) {

        // given
        var username = "linked-" + protocol.tag();
        var person = realm.upstreamPerson(username, protocol.person("before", "unproven.example"));

        // when
        var subject = signIn(protocol.alias(), username);
        var atFirst = realm.linkName(subject, protocol.alias());
        realm.moveUpstream(person, protocol.person("after", "unproven.example"));
        signIn(protocol.alias(), username);

        // then
        assertThat(atFirst).isEqualTo(protocol.person("before", "unproven.example"));
        assertThat(realm.linkName(subject, protocol.alias())).isEqualTo(protocol.person("after", "unproven.example"));
        assertThat(realm.account(subject).path("email").asString("")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void anAddressOnAProvenDomainIsStoredAndJoinsTheOrganization(Protocol protocol) {

        // given
        var address = protocol.person("ada", "proven.example");
        realm.prove("proven.example", Protocol.OIDC.alias());
        realm.upstreamPerson(address, address);

        // when
        var subject = signIn(protocol.alias(), address);

        // then
        var account = realm.account(subject);
        assertThat(account.path("email").asString()).isEqualTo(address);
        assertThat(account.path("emailVerified").asBoolean()).isTrue();
        assertThat(account.path("username").asString()).isEqualTo(address);
        assertThat(realm.isMember(subject)).isTrue();
    }

    @ParameterizedTest
    @EnumSource
    void theSignInAfterADomainIsProvenStoresTheAddress(Protocol protocol) {

        // given
        var domain = "later-" + protocol.tag() + ".example";
        var address = protocol.person("eve", domain);
        realm.upstreamPerson(address, address);
        var subject = signIn(protocol.alias(), address);
        assertThat(realm.account(subject).path("email").asString("")).isEmpty();

        // when
        realm.prove(domain, protocol.alias());
        var afterTheProof = signIn(protocol.alias(), address);

        // then
        assertThat(afterTheProof).isEqualTo(subject);
        assertThat(realm.account(subject).path("email").asString()).isEqualTo(address);
        assertThat(realm.account(subject).path("emailVerified").asBoolean()).isTrue();
        assertThat(realm.isMember(subject)).isTrue();
    }

    @Test
    void aDomainADirectoryVouchedForCoversTheAliasesOfItsConnectionOnly() {

        // given
        var domain = "vouched.example";
        var voucher = "address-voucher";
        realm.oidcConnection(voucher, voucher);
        realm.oidcConnection(voucher + "--sibling", voucher);
        realm.linkToTheOrganization(voucher);
        realm.linkToTheOrganization(voucher + "--sibling");
        realm.vouch(domain, voucher);
        for (var name : List.of("own", "sibling", "other")) {
            realm.upstreamPerson(name + "@" + domain, name + "@" + domain);
        }

        // when
        var own = signIn(voucher, "own@" + domain);
        var sibling = signIn(voucher + "--sibling", "sibling@" + domain);
        var other = signIn(Protocol.OIDC.alias(), "other@" + domain);

        // then
        assertThat(realm.account(own).path("email").asString("")).isEqualTo("own@" + domain);
        assertThat(realm.account(sibling).path("email").asString("")).isEqualTo("sibling@" + domain);
        assertThat(realm.account(other).path("email").asString("")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void anAccountWithNothingOnItGivesWayToTheOneHoldingTheAddress(Protocol protocol) {

        // given
        var domain = "earlier-" + protocol.tag() + ".example";
        var address = protocol.person("kim", domain);
        realm.upstreamPerson(address, address);
        var earlier = signIn(protocol.alias(), address);
        var holder = realm.accountHolding("holder-" + protocol.tag(), address);
        realm.givePassword(holder);
        realm.prove(domain, protocol.alias());

        try (var browser = new KeycloakBrowser()) {
            // when
            var asked = browser.arrive(protocol.alias(), address);
            var askedFirst = !browser.landed();
            var linkedUnconfirmed = realm.providersLinkedTo(holder);
            browser.confirmWithPassword(asked);

            // then
            assertThat(askedFirst).isTrue();
            assertThat(linkedUnconfirmed).isEmpty();
            assertThat(browser.token().get("sub").asString()).isEqualTo(holder);
            assertThat(realm.providersLinkedTo(holder)).containsExactly(protocol.alias());
            assertThat(realm.hasAccount(earlier)).isFalse();
        }
    }

    enum OnTheAccount {
        A_PASSWORD, ANOTHER_PROVIDER, A_MEMBERSHIP, A_FORMER_MEMBERSHIP;

        void put(String subject, String upstreamId) {

            switch (this) {
                case A_PASSWORD -> realm.givePassword(subject);
                case ANOTHER_PROVIDER -> realm.link(subject, SOCIAL, upstreamId);
                case A_MEMBERSHIP -> realm.join(subject);
                case A_FORMER_MEMBERSHIP -> {
                    realm.join(subject);
                    realm.leave(subject);
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource
    void anAccountWithSomethingOfItsOwnStaysAndTheAddressStaysWithItsHolder(OnTheAccount own) {

        // given
        var tag = own.name().toLowerCase(Locale.ROOT).replace('_', '-');
        var domain = tag + ".example";
        var address = "kim@" + domain;
        var person = realm.upstreamPerson(address, address);
        var subject = signIn(Protocol.OIDC.alias(), address);
        own.put(subject, person);
        var holder = realm.accountHolding("holder-" + tag, address);
        realm.prove(domain, Protocol.OIDC.alias());

        // when
        var again = signIn(Protocol.OIDC.alias(), address);

        // then
        assertThat(again).isEqualTo(subject);
        assertThat(realm.account(subject).path("email").asString("")).isEmpty();
        assertThat(realm.account(holder).path("email").asString()).isEqualTo(address);
    }

    @Test
    void anAccountWhosePastIsUnknownStays() {

        // given
        var address = "lee@unknown-past.example";
        var person = realm.upstreamPerson(address, address);
        var subject = realm.accountHolding("unknown-past", null);
        realm.link(subject, Protocol.OIDC.alias(), person);
        realm.accountHolding("holder-unknown-past", address);
        realm.prove("unknown-past.example", Protocol.OIDC.alias());

        // when / then
        assertThat(signIn(Protocol.OIDC.alias(), address)).isEqualTo(subject);
    }

    @ParameterizedTest
    @EnumSource
    void somebodyWhoseProviderGivesNoAddressSignsIn(Protocol protocol) {

        // given
        var username = "noaddress-" + protocol.tag();
        realm.upstreamPerson(username, null);

        // when
        var subject = signIn(protocol.alias(), username);
        var again = signIn(protocol.alias(), username);

        // then
        assertThat(again).isEqualTo(subject);
        assertThat(realm.account(subject).path("email").asString("")).isEmpty();
    }

    private static String signIn(String alias, String username) {

        try (var browser = new KeycloakBrowser()) {
            var subject = browser.signIn(alias, username).get("sub").asString();
            realm.removeWhenDone(subject);
            return subject;
        }
    }
}

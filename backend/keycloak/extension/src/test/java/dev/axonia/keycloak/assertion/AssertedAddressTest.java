package dev.axonia.keycloak.assertion;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.SubjectCredentialManager;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssertedAddressTest {

    private static final String ADDRESS = "ada@northwind.example";

    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);
    private final KeycloakSession session = Arrivals.northwind();
    private final UserProvider users = mock(UserProvider.class);

    @Test
    void aProvenAddressIsKeptAndNamesTheAccount() {

        var context = Arrivals.through(Arrivals.connection(), ADDRESS);

        AssertedAddress.settle(session, context);

        assertThat(context.getEmail()).isEqualTo(ADDRESS);
        assertThat(context.getModelUsername()).isEqualTo(ADDRESS);
    }

    @Test
    void anUnprovenAddressIsDroppedAndTheAccountIsNamedAfterTheConnectionAndTheSubject() {

        var context = Arrivals.through(Arrivals.connection(), "bob@elsewhere.example");
        context.setId("bob@elsewhere.example");
        context.setUsername("bob");

        AssertedAddress.settle(session, context);

        assertThat(context.getEmail()).isNull();
        assertThat(context.getModelUsername()).startsWith("northwind.").doesNotContain("@", "bob");
        assertThat(context.getUsername()).isEqualTo("bob@elsewhere.example");
    }

    @Test
    void anAddressNobodyHoldsIsStoredAsTrustedAsTheConnectionIs() {

        when(session.users()).thenReturn(users);

        AssertedAddress.store(session, realm, user, Arrivals.through(Arrivals.connection(), ADDRESS));

        verify(user).setEmail(ADDRESS);
        verify(user).setEmailVerified(true);
    }

    @Test
    void anAddressSomebodyElseHoldsIsLeftWithThem() {

        when(session.users()).thenReturn(users);
        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(mock(UserModel.class));

        AssertedAddress.store(session, realm, user, Arrivals.through(Arrivals.connection(), ADDRESS));

        verify(user, never()).setEmail(any());
    }

    @Test
    void theAddressTheAccountHoldsAlreadyIsNotWrittenAgain() {

        when(user.getEmail()).thenReturn("Ada@northwind.example");

        AssertedAddress.store(session, realm, user, Arrivals.through(Arrivals.connection(), ADDRESS));

        verify(user, never()).setEmail(any());
        verify(user, never()).setEmailVerified(anyBoolean());
    }

    @Test
    void anArrivalWithoutAnAddressLeavesTheAccountAsItIs() {

        AssertedAddress.store(session, realm, user, Arrivals.through(Arrivals.connection(), null));

        verify(user, never()).setEmail(any());
    }

    @Test
    void aSignInNameThatLooksLikeAnAddressDoesNotNameTheLink() {

        var address = Arrivals.through(Arrivals.connection(), null);
        address.setUsername("bob@elsewhere.example");
        var nameless = Arrivals.through(Arrivals.connection(), null);
        var plain = Arrivals.through(Arrivals.connection(), null);
        plain.setUsername("bob");

        when(session.users()).thenReturn(users);
        List.of(address, nameless, plain).forEach(context -> AssertedAddress.nameTheLink(session, realm, context));

        assertThat(address.getUsername()).startsWith("northwind.").doesNotContain("@");
        assertThat(nameless.getUsername()).isEqualTo(address.getUsername());
        assertThat(plain.getUsername()).isEqualTo("bob");
    }

    @Test
    void anAddressTheConnectionSuppliedFollowsIt() {

        holding("before@northwind.example", link(Arrivals.ALIAS, "before@northwind.example"));

        assertThat(storing(ADDRESS)).isTrue();
        verify(user).setEmail(ADDRESS);
    }

    @Test
    void anAddressTheConnectionSuppliedFollowsItWhenKeycloakRenamedTheLinkFirst() {

        holding("before@northwind.example", link(Arrivals.ALIAS, ADDRESS));
        when(users.getUserByFederatedIdentity(any(), any())).thenReturn(user);
        when(users.getFederatedIdentity(realm, user, Arrivals.ALIAS))
                .thenReturn(link(Arrivals.ALIAS, "before@northwind.example"));
        var context = Arrivals.through(Arrivals.connection(), ADDRESS);

        AssertedAddress.nameTheLink(session, realm, context);

        assertThat(AssertedAddress.store(session, realm, user, context)).isTrue();
    }

    @Test
    void anAddressAnyAliasOfTheConnectionOrItsPredecessorSuppliedFollowsIt() {

        Arrivals.realmHolds(session, List.of(Arrivals.provider("northwind--eu", Arrivals.CONNECTION),
                Arrivals.provider("old", "old-connection")));
        holding("before@northwind.example", link("northwind--eu", "before@northwind.example"), link("old", "bob"));
        var succeeding = Arrivals.connection();
        succeeding.getConfig().put("axonia.succeeds", "old-connection");

        assertThat(AssertedAddress.store(session, realm, user, Arrivals.through(succeeding, ADDRESS))).isTrue();
        assertThat(storing(ADDRESS)).isFalse();
    }

    @Test
    void anAddressTheConnectionDidNotSupplyStays() {

        Arrivals.realmHolds(session, List.of(Arrivals.provider("social", null)));
        var supplied = "before@northwind.example";
        holding(supplied, link(Arrivals.ALIAS, "someone@northwind.example"));
        assertThat(storing(ADDRESS)).isFalse();
        holding(supplied, link(Arrivals.ALIAS, supplied), link("social", "bob"));
        assertThat(storing(ADDRESS)).isFalse();
        holding(supplied, link(Arrivals.ALIAS, supplied), link("gone", "bob"));
        assertThat(storing(ADDRESS)).isFalse();
        holding("bob@elsewhere.example", link(Arrivals.ALIAS, "bob@elsewhere.example"));
        assertThat(storing(ADDRESS)).isFalse();
        holding(supplied, link(Arrivals.ALIAS, supplied));
        when(user.credentialManager().isConfiguredFor("password")).thenReturn(true);
        assertThat(storing(ADDRESS)).isFalse();

        verify(user, never()).setEmail(any());
    }

    private void holding(String address, FederatedIdentityModel... links) {

        when(session.users()).thenReturn(users);
        when(user.getEmail()).thenReturn(address);
        var credentials = mock(SubjectCredentialManager.class);
        when(user.credentialManager()).thenReturn(credentials);
        when(users.getFederatedIdentitiesStream(realm, user)).thenAnswer(call -> Stream.of(links));
    }

    private boolean storing(String address) {
        return AssertedAddress.store(session, realm, user, Arrivals.through(Arrivals.connection(), address));
    }

    private static FederatedIdentityModel link(String alias, String name) {
        return new FederatedIdentityModel(alias, "upstream-subject", name);
    }

    @Test
    void theLinkTakesTheNameOfTheLatestArrival() {

        var held = new FederatedIdentityModel(Arrivals.ALIAS, "upstream-subject", "before@elsewhere.example", "token");

        var renamed = rename(held, "after@elsewhere.example");

        verify(users).updateFederatedIdentity(eq(realm), eq(user), renamed.capture());
        assertThat(renamed.getValue().getUserName()).isEqualTo("after@elsewhere.example");
        assertThat(renamed.getValue().getUserId()).isEqualTo("upstream-subject");
        assertThat(renamed.getValue().getToken()).isEqualTo("token");
    }

    @Test
    void aLinkAlreadyNamedSoIsNotWrittenAgain() {

        rename(new FederatedIdentityModel(Arrivals.ALIAS, "upstream-subject", "same@elsewhere.example"),
                "same@elsewhere.example");
        rename(null, "same@elsewhere.example");

        verify(users, never()).updateFederatedIdentity(any(), any(), any());
    }

    private ArgumentCaptor<FederatedIdentityModel> rename(FederatedIdentityModel held, String arriving) {

        when(session.users()).thenReturn(users);
        when(users.getFederatedIdentity(realm, user, Arrivals.ALIAS)).thenReturn(held);
        var context = Arrivals.through(Arrivals.connection(), null);
        context.setUsername(arriving);
        AssertedAddress.renameLink(session, realm, user, context);
        return ArgumentCaptor.forClass(FederatedIdentityModel.class);
    }
}

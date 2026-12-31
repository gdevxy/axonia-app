package dev.axonia.keycloak.assertion;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.credential.CredentialModel;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.SubjectCredentialManager;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EarlierAccountTest {

    private static final String ADDRESS = "ada@northwind.example";
    private static final String SIBLING = "northwind--eu";

    private final KeycloakSession session = Arrivals.northwind();
    private final RealmModel realm = mock(RealmModel.class);
    private final UserProvider users = mock(UserProvider.class);
    private final UserModel account = mock(UserModel.class);
    private final SubjectCredentialManager credentials = mock(SubjectCredentialManager.class);

    private final MeterRegistry meters = new SimpleMeterRegistry();
    private double before;

    @BeforeEach
    void anEarlierAccountWithNothingOnItAndAnotherHoldingTheAddress() {

        when(session.users()).thenReturn(users);
        when(users.getUserByFederatedIdentity(eq(realm), any())).thenReturn(account);
        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(mock(UserModel.class));
        when(account.isEnabled()).thenReturn(true);
        when(account.credentialManager()).thenReturn(credentials);
        when(credentials.getStoredCredentialsStream()).thenAnswer(call -> Stream.empty());
        when(account.getFirstAttribute(NewAccount.ATTRIBUTE)).thenReturn("true");
        Arrivals.realmHolds(session,
                List.of(Arrivals.provider(SIBLING, Arrivals.CONNECTION), Arrivals.provider("social", null)));
        linkedThrough(Arrivals.ALIAS, SIBLING);
        Metrics.addRegistry(meters);
        before = keptApart();
    }

    @AfterEach
    void noMeters() {
        Metrics.removeRegistry(meters);
    }

    private static double keptApart() {
        return Metrics.counter(KeptApart.METER).count();
    }

    @Test
    void itIsRemovedWhicheverAliasesOfTheConnectionItHas() {

        arrive(ADDRESS);

        verify(users).removeUser(realm, account);
        assertThat(keptApart()).isEqualTo(before);
    }

    @Test
    void anOrganizationNowOrBeforeKeepsItAndSoDoesAnUnknownPast() {

        when(account.getFirstAttribute(NewAccount.ATTRIBUTE)).thenReturn(null);

        arrive(ADDRESS);

        assertThatItStays();
        assertThat(keptApart()).isEqualTo(before + 1);
    }

    @Test
    void anAccountKeptApartIsCountedOnceASignIn() {

        when(account.isEnabled()).thenReturn(false);
        var arrival = Arrivals.through(Arrivals.connection(), ADDRESS);

        EarlierAccount.giveWay(session, realm, arrival);
        EarlierAccount.giveWay(session, realm, arrival);

        assertThat(keptApart()).isEqualTo(before + 1);
    }

    @Test
    void itStaysWhenTheAddressDoesNotCount() {

        arrive(null);

        assertThatItStays();
    }

    @Test
    void itStaysWhenNobodyElseHoldsTheAddress() {

        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(null);

        arrive(ADDRESS);

        assertThatItStays();
    }

    @Test
    void anAccountWithAnAddressStaysAndSoDoesNobody() {

        when(account.getEmail()).thenReturn("ada@elsewhere.example");
        arrive(ADDRESS);
        when(users.getUserByFederatedIdentity(eq(realm), any())).thenReturn(null);
        arrive(ADDRESS);

        assertThatItStays();
    }

    @Test
    void anotherWayInKeepsIt() {

        linkedThrough(Arrivals.ALIAS, "social");
        arrive(ADDRESS);
        linkedThrough(Arrivals.ALIAS);
        when(credentials.getStoredCredentialsStream()).thenAnswer(call -> Stream.of(new CredentialModel()));
        arrive(ADDRESS);

        assertThatItStays();
    }

    @Test
    void anAccountAnAdministratorSwitchedOffStaysSwitchedOff() {

        when(account.isEnabled()).thenReturn(false);

        arrive(ADDRESS);

        assertThatItStays();
    }

    private void arrive(String address) {
        EarlierAccount.giveWay(session, realm, Arrivals.through(Arrivals.connection(), address));
    }

    private void assertThatItStays() {
        verify(users, never()).removeUser(any(), any());
    }

    private void linkedThrough(String... aliases) {

        when(users.getFederatedIdentitiesStream(realm, account)).thenAnswer(
                call -> Stream.of(aliases).map(alias -> new FederatedIdentityModel(alias, "upstream-subject", "ada")));
    }
}

package dev.axonia.broker.application;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.MemberActivation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class WaysInTest {

    private static final String COMPANY = "northwind";
    private static final String ALICE = "alice-sub";

    @Mock
    private MemberIdentityLinks links;

    @Mock
    private PasswordCredentials passwords;

    @Mock
    private SsoConnectionStore connections;

    @Mock
    private ConnectionRouting routing;

    @Mock
    private MemberActivation members;

    @InjectMocks
    private WaysIn sut;

    @ParameterizedTest
    @ValueSource(strings = {"google", "github"})
    void aSocialLoginOwnsWhateverElseIsLinked(String social) {

        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("northwind-okta", social));

        assertThat(sut.ownedByPerson(ALICE)).isTrue();
        verifyNoInteractions(passwords);
    }

    @Test
    void aPasswordOwns() {

        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("northwind-okta"));
        when(passwords.hasPassword(ALICE)).thenReturn(true);

        assertThat(sut.ownedByPerson(ALICE)).isTrue();
    }

    @Test
    void aCompanyLoginAloneDoesNotOwn() {

        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("northwind-google"));

        assertThat(sut.ownedByPerson(ALICE)).isFalse();
    }

    @Test
    void ownershipThatCannotBeReadIsNotGuessed() {

        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of());
        when(passwords.hasPassword(ALICE)).thenThrow(new RestClientException("Keycloak down"));

        assertThatThrownBy(() -> sut.ownedByPerson(ALICE)).isInstanceOf(RestClientException.class);
    }

    @Test
    void aDirectoryVouchesWithoutAskingTheIdentityProvider() {

        when(members.isDirectoryManaged(COMPANY, ALICE)).thenReturn(true);

        assertThat(sut.vouchedBy(COMPANY, ALICE)).isTrue();
        verifyNoInteractions(links);
    }

    @Test
    void aCompanyWithoutAConnectionVouchesForNobodyWithoutAskingTheIdentityProvider() {

        when(connections.findByOrganizationId(COMPANY)).thenReturn(List.of());

        assertThat(sut.vouchedBy(COMPANY, ALICE)).isFalse();
        verifyNoInteractions(links);
    }

    @Test
    void anyAliasOfAnyConnectionVouches() {

        givenTwoConnections();
        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google", "northwind-entra--two"));

        assertThat(sut.vouchedBy(COMPANY, ALICE)).isTrue();
    }

    @Test
    void anotherCompanysAliasDoesNotVouch() {

        givenTwoConnections();
        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google", "contoso-okta"));

        assertThat(sut.vouchedBy(COMPANY, ALICE)).isFalse();
    }

    @Test
    void oneAccountReadsEachWayInOnceHoweverOftenItIsAsked() {

        givenTwoConnections();
        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("contoso-okta"));
        when(passwords.hasPassword(ALICE)).thenReturn(true);
        var account = sut.of(ALICE);

        assertThat(account.ownedByPerson()).isTrue();
        assertThat(account.vouchedBy(COMPANY)).isFalse();
        assertThat(account.ownedByPerson()).isTrue();
        assertThat(account.vouchedBy(COMPANY)).isFalse();

        verify(links).federatedIdentitiesOf(ALICE);
        verify(passwords).hasPassword(ALICE);
    }

    @Test
    void anotherAccountReadsAfresh() {

        when(links.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google"), List.of());

        assertThat(sut.ownedByPerson(ALICE)).isTrue();
        assertThat(sut.ownedByPerson(ALICE)).isFalse();
    }

    private void givenTwoConnections() {

        var okta = SsoConnectionRecord.builder().id(1L).build();
        var entra = SsoConnectionRecord.builder().id(2L).build();
        when(connections.findByOrganizationId(COMPANY)).thenReturn(List.of(okta, entra));
        when(routing.everyAliasOf(okta)).thenReturn(List.of("northwind-okta"));
        when(routing.everyAliasOf(entra)).thenReturn(List.of("northwind-entra", "northwind-entra--two"));
    }
}

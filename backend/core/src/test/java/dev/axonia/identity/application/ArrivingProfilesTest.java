package dev.axonia.identity.application;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.application.port.out.VouchedAddresses;
import dev.axonia.identity.domain.ArrivingProfile;
import dev.axonia.identity.domain.UserAccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class ArrivingProfilesTest {

    private static final UserAccount PUSHED = UserAccount.builder().id(1L).active(true).externalId("ext-1").build();
    private static final UserAccount PRESENT = UserAccount.builder().id(2L).active(true).userId("somebody").build();

    private static final UserAccount OFF = UserAccount.builder().id(3L).active(false).externalId("ext-3").build();

    @Mock
    private UserStore users;

    @Mock
    private VouchedAddresses vouchedAddresses;

    @InjectMocks
    private ArrivingProfiles sut;

    @Test
    void theAddressOfTheTokenComesFirstAndSettlesIt() {

        // given
        when(users.findAllByEmail("northwind", "alice@token.test")).thenReturn(List.of(PUSHED));

        // when / then
        assertThat(sut.of("northwind", arrivingAs("alice@token.test")).unclaimed()).contains(PUSHED);
        verifyNoInteractions(vouchedAddresses);
    }

    @Test
    void theVouchedAddressesFollowWhereTheTokensOwnMatchesNobody() {

        // given
        when(users.findAllByEmail(eq("northwind"), any())).thenReturn(List.of());
        when(users.findAllByEmail("northwind", "alice@taken.test")).thenReturn(List.of(PRESENT));
        when(users.findAllByEmail("northwind", "alice@pushed.test")).thenReturn(List.of(PUSHED));
        when(users.hasProfilesAwaitingArrival("northwind")).thenReturn(true);
        when(vouchedAddresses.of("northwind", "alice"))
                .thenReturn(List.of(" ", "alice@unknown.test", "alice@taken.test", "alice@pushed.test"));

        // when / then
        assertThat(sut.of("northwind", arrivingAs("alice@token.test")).unclaimed()).contains(PUSHED);
        verify(users, never()).findAllByEmail("northwind", " ");
    }

    @ParameterizedTest
    @CsvSource({"alice@pushed.test, alice@off.test", "alice@off.test, alice@pushed.test"})
    void ofSeveralVouchedAddressesTheSwitchedOffOneDecides(String first, String second) {

        // given
        when(users.findAllByEmail("northwind", "alice@pushed.test")).thenReturn(List.of(PUSHED));
        when(users.findAllByEmail("northwind", "alice@off.test")).thenReturn(List.of(OFF));
        when(users.hasProfilesAwaitingArrival("northwind")).thenReturn(true);
        when(vouchedAddresses.of("northwind", "alice")).thenReturn(List.of(first, second));

        // when
        var actual = sut.of("northwind", arrivingAs(null));

        // then
        assertThat(actual.switchedOff()).isTrue();
        assertThat(actual.unclaimed()).contains(OFF);
    }

    @Test
    void theyFollowAtOnceWhereTheTokenCarriesNone() {

        // given
        when(users.findAllByEmail("northwind", "alice@pushed.test")).thenReturn(List.of(PUSHED));
        when(users.hasProfilesAwaitingArrival("northwind")).thenReturn(true);
        when(vouchedAddresses.of("northwind", "alice")).thenReturn(List.of("alice@pushed.test"));

        // when / then
        assertThat(sut.of("northwind", arrivingAs(null)).unclaimed()).contains(PUSHED);
        assertThat(sut.of("northwind", arrivingAs(" ")).unclaimed()).contains(PUSHED);
    }

    @Test
    void nothingIsAskedWhereNoProfileWaits() {

        // when / then
        assertThat(sut.of("northwind", arrivingAs(null))).isEqualTo(ArrivingProfile.NONE);
        verifyNoInteractions(vouchedAddresses);
    }

    @Test
    void anUnansweredQuestionIsNoAnswer() {

        // given
        when(users.hasProfilesAwaitingArrival("northwind")).thenReturn(true);
        when(vouchedAddresses.of("northwind", "alice")).thenThrow(new IllegalStateException("unavailable"));

        // when / then
        assertThatThrownBy(() -> sut.of("northwind", arrivingAs(null))).hasMessage("unavailable");
    }

    private static IdentityClaims arrivingAs(String email) {

        return IdentityClaims.builder().organizationId("northwind").userId("alice").email(email).build();
    }
}

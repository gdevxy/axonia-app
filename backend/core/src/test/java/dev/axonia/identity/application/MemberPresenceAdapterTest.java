package dev.axonia.identity.application;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.identity.api.FixedEndedMemberships;
import dev.axonia.identity.api.MemberPresence.Presence;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.UserAccountMother;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class MemberPresenceAdapterTest {

    @Mock
    private UserStore users;

    private MemberPresenceAdapter sut;

    @BeforeEach
    void setUp() {

        sut = new MemberPresenceAdapter(FixedEndedMemberships.of(Set.of("gone")), users);
    }

    @Test
    void whoseMembershipEndedIsOutWithoutTheirProfileBeingRead() {

        // when / then
        assertThat(sut.isOut("northwind", "gone")).isTrue();
        verifyNoInteractions(users);
    }

    /** A flag nobody has set reads as on. */
    @ParameterizedTest
    @CsvSource({"true, IN", ", IN", "false, OUT"})
    void theProfileDecidesOtherwise(Boolean active, Presence expected) {

        // given
        when(users.findByOrganizationIdAndUserId("northwind", "alice"))
                .thenReturn(Optional.of(UserAccountMother.any().active(active).build()));

        // when / then
        assertThat(sut.of("northwind", "alice")).isEqualTo(expected);
    }

    @Test
    void somebodyWithoutAProfileIsUnknownRatherThanOut() {

        // when / then
        assertThat(sut.of("northwind", "newcomer")).isEqualTo(Presence.UNKNOWN);
        assertThat(sut.isOut("northwind", "newcomer")).isFalse();
    }
}

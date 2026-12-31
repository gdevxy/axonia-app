package dev.axonia.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

import dev.axonia.identity.api.DirectoryDecision;
import dev.axonia.identity.api.FixedEndedMemberships;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.application.port.out.VouchedAddresses;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class EndedMembershipCheckTest {

    private static final Instant NOW = Instant.parse("2026-12-31T08:00:00Z");

    private static final IdentityClaims ALICE = IdentityClaims.builder().userId("alice").organizationId("northwind")
            .email("alice@example.test").build();

    private static final UserAccount PUSHED = UserAccount.builder().id(3L).externalId("ext-3").active(true).build();

    @Mock
    private UserStore users;

    @Mock
    private VouchedAddresses vouchedAddresses;

    @Mock
    private OrganizationRegistry organizations;

    @Mock
    private ApplicationEventPublisher events;

    private EndedMembershipCheck sut;

    @BeforeEach
    void setUp() {

        var presence = new MemberPresenceAdapter(FixedEndedMemberships.of(Set.of("gone")), users);
        var arrivingProfiles = new ArrivingProfiles(users, vouchedAddresses);
        sut = new EndedMembershipCheck(presence, arrivingProfiles, new SwitchedOffArrival(presence, arrivingProfiles,
                users, organizations, events, Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    @Test
    void whoseMembershipEndedIsOutWithoutAnyProfileBeingRead() {

        // when / then
        assertThat(sut.isOut("northwind", IdentityClaims.builder().userId("gone").build())).isTrue();
        verifyNoInteractions(users);
    }

    @Test
    void theirOwnProfileDecidesForSomebodyWhoHasOne() {

        // given
        when(users.findByOrganizationIdAndUserId("northwind", "alice")).thenReturn(profile(false), profile(true));

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isTrue();
        assertThat(sut.isOut("northwind", ALICE)).isFalse();
        verify(users, never()).findAllByEmail(any(), any());
    }

    @Test
    void somebodyNewIsLetInWithoutALock() {

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isFalse();
        verifyNoInteractions(organizations, events);
    }

    @Test
    void somebodySwitchedOffBeforeTheirFirstSignInIsOutAndTakesTheProfile() {

        // given
        when(users.findAllByEmail("northwind", "alice@example.test")).thenReturn(switchedOff(null));

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isTrue();
        var order = inOrder(organizations, users, events);
        order.verify(organizations).lockMembership("northwind");
        order.verify(users).attachSub(3L, "alice", NOW);
        order.verify(events).publishEvent(new DirectoryDecision("northwind", "alice", false));
    }

    @Test
    void aProfileOfAnotherSubjectStaysTheirs() {

        // given
        when(users.findAllByEmail("northwind", "alice@example.test")).thenReturn(switchedOff("alice-before"));

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isTrue();
        verify(users, never()).attachSub(any(), any(), any());
        verifyNoInteractions(events);
    }

    @Test
    void aSecondRequestAtTheSameMomentFindsTheProfileTaken() {

        // given
        when(users.findAllByEmail("northwind", "alice@example.test")).thenReturn(switchedOff(null));
        when(users.findByOrganizationIdAndUserId("northwind", "alice")).thenReturn(Optional.empty(), profile(false));

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isTrue();
        verify(users, never()).attachSub(any(), any(), any());
    }

    @Test
    void somebodySwitchedOnMeanwhileIsLetIn() {

        // given
        when(users.findAllByEmail("northwind", "alice@example.test")).thenReturn(switchedOff(null), List.of(PUSHED));

        // when / then
        assertThat(sut.isOut("northwind", ALICE)).isFalse();
        verify(users, never()).attachSub(any(), any(), any());
        verifyNoInteractions(events);
    }

    @Test
    void somebodySwitchedOffAtAnAddressTheirOrganizationVouchesForIsOutAndTakesTheProfile() {

        // given
        when(users.hasProfilesAwaitingArrival("northwind")).thenReturn(true);
        when(vouchedAddresses.of("northwind", "alice")).thenReturn(List.of("alice@northwind.test"));
        when(users.findAllByEmail("northwind", "alice@northwind.test")).thenReturn(switchedOff(null));

        // when / then
        assertThat(sut.isOut("northwind", IdentityClaims.builder().userId("alice").build())).isTrue();
        verify(users).attachSub(3L, "alice", NOW);
        verify(events).publishEvent(new DirectoryDecision("northwind", "alice", false));
    }

    private static Optional<UserAccount> profile(boolean active) {

        return Optional.of(UserAccount.builder().id(1L).userId("alice").active(active).build());
    }

    private static List<UserAccount> switchedOff(String subject) {

        return List.of(UserAccount.builder().id(3L).userId(subject).externalId("ext-3").active(false).build());
    }
}

package dev.axonia.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

import dev.axonia.identity.api.MemberDeactivated;
import dev.axonia.identity.application.port.out.DirectoryGroupMemberStore;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.identity.domain.UserAccountMother;
import dev.axonia.identity.domain.UserArrival;
import dev.axonia.identity.domain.UserUpsert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class MemberActivationAdapterTest {

    private static final Instant NOW = Instant.parse("2027-01-05T10:00:00Z");

    @Mock
    private UserStore userStore;

    @Mock
    private DirectoryGroupMemberStore directoryGroupMemberStore;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private ScimTokens scimTokens;

    private MemberActivationAdapter sut;

    @BeforeEach
    void setUp() {

        sut = new MemberActivationAdapter(userStore, directoryGroupMemberStore, eventPublisher,
                FixedNamePatterns.none(), scimTokens, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void deactivatingAnActivePersonIsAnnounced() {

        // given
        when(userStore.changeActive("acme", "alice", false, NOW)).thenReturn(true);

        // when
        sut.deactivate("acme", "alice");

        // then
        verify(eventPublisher).publishEvent(new MemberDeactivated("acme", "alice"));
    }

    @Test
    void deactivatingSomebodyWithoutAnActiveProfileIsQuiet() {

        // given
        when(userStore.changeActive("acme", "alice", false, NOW)).thenReturn(false);

        // when
        sut.deactivate("acme", "alice");

        // then
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void reactivatingTurnsTheProfileOnAgain() {

        // when
        sut.reactivate("acme", "alice");

        // then
        verify(userStore).changeActive("acme", "alice", true, NOW);
    }

    @Test
    void whoseProfileIsOnIsAnsweredForManyAtOnce() {

        // given
        when(userStore.findByOrganizationIdAndUserIdIn(eq("acme"), any()))
                .thenReturn(List.of(UserAccountMother.any().userId("alice").active(true).build(),
                        UserAccountMother.any().userId("bob").active(false).build()));

        // when / then
        assertThat(sut.switchedOnAmong("acme", Set.of("alice", "bob"))).containsExactly("alice");
    }

    @Test
    void nobodyIsLookedUpWhereNobodyIsAskedAbout() {

        // when / then
        assertThat(sut.switchedOnAmong("acme", Set.of())).isEmpty();
        verifyNoInteractions(userStore);
    }

    @Test
    void aDirectoryIsConnectedWhileItHoldsALiveKey() {

        // given
        when(scimTokens.anyLive("acme")).thenReturn(true, false);

        // when / then
        assertThat(sut.isDirectoryConnected("acme")).isTrue();
        assertThat(sut.isDirectoryConnected("acme")).isFalse();
    }

    @Test
    void aMemberOfADirectoryGroupIsDirectoryManaged() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice"))
                .thenReturn(Optional.of(UserAccountMother.any().organizationId("acme").scimId("scim-1").build()));
        when(directoryGroupMemberStore.isInAnyGroup("acme", "scim-1")).thenReturn(true);

        // when / then
        assertThat(sut.isDirectoryManaged("acme", "alice")).isTrue();
    }

    @Test
    void somebodyTheDirectorySwitchedOffIsDeactivatedByIt() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice")).thenReturn(Optional
                .of(UserAccountMother.any().organizationId("acme").externalId("directory-1").active(false).build()));

        // when / then
        assertThat(sut.isDeactivatedByDirectory("acme", "alice")).isTrue();
    }

    @Test
    void anActiveProfileIsNeverDeactivatedByTheDirectory() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice")).thenReturn(Optional
                .of(UserAccountMother.any().organizationId("acme").externalId("directory-1").active(true).build()));

        // when / then
        assertThat(sut.isDeactivatedByDirectory("acme", "alice")).isFalse();
    }

    @Test
    void somebodySwitchedOffWithoutADirectoryIsNotDeactivatedByOne() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice")).thenReturn(Optional.of(UserAccountMother.any()
                .organizationId("acme").scimId("scim-1").externalId(null).active(false).build()));

        // when / then
        assertThat(sut.isDeactivatedByDirectory("acme", "alice")).isFalse();
    }

    @Test
    void howSomebodyArrivedDoesNotMakeThemDirectoryManaged() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice")).thenReturn(Optional.of(
                UserAccountMother.any().organizationId("acme").scimId("scim-1").arrival(UserArrival.SYNCED).build()));

        // when / then
        assertThat(sut.isDirectoryManaged("acme", "alice")).isFalse();
    }

    @Test
    void somebodyWithoutAProfileIsNotDirectoryManaged() {

        // given
        when(userStore.findByOrganizationIdAndUserId("acme", "alice")).thenReturn(Optional.empty());

        // when / then
        assertThat(sut.isDirectoryManaged("acme", "alice")).isFalse();
    }

    @Test
    void somebodyWithoutAProfileGetsOneThatIsOff() {

        // when
        sut.ensureProfile("acme", "alice", "Alice Anderson");

        // then
        assertThat(insertedProfile()).satisfies(profile -> {
            assertThat(profile.organizationId()).isEqualTo("acme");
            assertThat(profile.userId()).isEqualTo("alice");
            assertThat(profile.displayName()).isEqualTo("Alice Anderson");
            assertThat(profile.scimId()).isNotBlank();
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = " ")
    void somebodyNobodyKnowsTheNameOfIsStillListed(String name) {

        // when
        sut.ensureProfile("acme", "alice", name);

        // then
        assertThat(insertedProfile().displayName()).isEqualTo("Unnamed member");
    }

    private UserUpsert insertedProfile() {

        var inserted = ArgumentCaptor.forClass(UserUpsert.class);
        verify(userStore).insertInactive(inserted.capture(), eq(NOW));
        return inserted.getValue();
    }
}

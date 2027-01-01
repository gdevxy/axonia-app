package dev.axonia.hub.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.community.api.Communities;
import dev.axonia.hub.application.LiveInvites.LiveInvite;
import dev.axonia.hub.application.port.out.CommunityInviteAccess;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InviteServiceTest {

    @Mock
    private CommunityInviteStore inviteStore;
    @Mock
    private CommunityInviteAccess inviteAccess;
    @Mock
    private Organizations organizations;
    @Mock
    private OrganizationRegistry registry;
    @Mock
    private ClaimsReader claimsReader;
    @Mock
    private UserDirectory userDirectory;
    @Mock
    private HubCards hubCards;
    @Mock
    private MediaLinks mediaLinks;
    @Mock
    private LiveInvites liveInvites;
    @Mock
    private Communities communities;

    @InjectMocks
    private InviteService sut;

    private void stubHub() {
        when(organizations.current())
                .thenReturn(Organization.builder().id("rust-hub").kind(OrganizationKind.HUB).build());
        lenient().when(registry.lockMembership("rust-hub"))
                .thenReturn(Organization.builder().id("rust-hub").kind(OrganizationKind.HUB).build());
    }

    private void stubAda() {
        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("sub-1").displayName("Ada").build());
    }

    private static CommunityInvite.CommunityInviteBuilder invite() {
        return CommunityInvite.builder().id(11L).organizationId("rust-hub").code("aB3xK9pQ2fZ").createdBy("sub-1")
                .useCount(0);
    }

    private static LiveInvite live(OrganizationKind kind, String name) {
        return new LiveInvite(invite().build(), Organization.builder().id("rust-hub").name(name).kind(kind)
                .lifecycleState(OrganizationLifecycleState.ACTIVE).build());
    }

    private static UserDirectory.DirectoryUser inviter(MemberStatus status) {
        return new UserDirectory.DirectoryUser("sub-1", "Ada", "ada@example.org", null, null, status);
    }

    @Test
    void create_mintsCodeWithComputedExpiry() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteStore.add(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.create("rust-hub", new CreateInviteRequest(7, 25));

        // then
        assertThat(actual.code()).matches("[A-Za-z0-9]{11}");
        assertThat(actual.creatorName()).isEqualTo("Ada");
        assertThat(actual.maxUses()).isEqualTo(25);
        assertThat(actual.expiresAt()).isAfter(Instant.now().plusSeconds(6 * 24 * 3600));
    }

    @Test
    void create_withoutLimits_storesNulls() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteStore.add(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.create("rust-hub", new CreateInviteRequest(null, null));

        // then
        assertThat(actual.expiresAt()).isNull();
        assertThat(actual.maxUses()).isNull();
    }

    @Test
    void create_refusesEnterpriseOrganizations() {
        // given
        when(organizations.current())
                .thenReturn(Organization.builder().id("acme").kind(OrganizationKind.ENTERPRISE).build());

        // when / then — assert the stable code the way the exception carries it: check how
        // HubServiceTest asserts HUB_SLUG_TAKEN and use the same idiom if this one differs
        assertThatThrownBy(() -> sut.create("acme", new CreateInviteRequest(null, null)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "INVITES_HUB_ONLY");
    }

    @Test
    void create_refusesForeignSlugAsNotFound() {
        // given
        stubHub();

        // when / then
        assertThatThrownBy(() -> sut.create("other-hub", new CreateInviteRequest(null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_refusesWithoutInviteCapability() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> sut.create("rust-hub", new CreateInviteRequest(null, null)))
                .isInstanceOf(ForbiddenException.class);
        verify(inviteStore, never()).add(any());
    }

    @Test
    void list_organizerSeesAllActiveLinksWithCreatorNames() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteAccess.isOrganizer("rust-hub", "sub-1")).thenReturn(true);
        var live = invite().build();
        var revoked = invite().id(12L).code("revokedCode").revokedAt(Instant.now()).build();
        when(inviteStore.listNewestFirst("rust-hub")).thenReturn(List.of(live, revoked));
        when(userDirectory.byIds("rust-hub", List.of("sub-1")))
                .thenReturn(List.of(new UserDirectory.DirectoryUser("sub-1", "Ada", "ada@example.org", null, null,
                        UserDirectory.MemberStatus.PRESENT)));

        // when
        var actual = sut.list("rust-hub");

        // then — revoked/expired/exhausted links do not appear
        assertThat(actual).hasSize(1);
        assertThat(actual.getFirst().creatorName()).isEqualTo("Ada");
    }

    @Test
    void list_memberSeesOnlyOwnLinks() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteAccess.isOrganizer("rust-hub", "sub-1")).thenReturn(false);
        when(inviteStore.listNewestFirstCreatedBy("rust-hub", "sub-1")).thenReturn(List.of(invite().build()));
        when(userDirectory.byIds("rust-hub", List.of("sub-1")))
                .thenReturn(List.of(new UserDirectory.DirectoryUser("sub-1", "Ada", "ada@example.org", null, null,
                        UserDirectory.MemberStatus.PRESENT)));

        // when / then
        assertThat(sut.list("rust-hub")).hasSize(1);
    }

    @Test
    void list_refusesWithoutInviteCapability() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> sut.list("rust-hub")).isInstanceOf(ForbiddenException.class);
        verify(inviteStore, never()).listNewestFirst(any());
    }

    @Test
    void list_creatorWithoutDisplayName_yieldsNullCreatorName() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteAccess.isOrganizer("rust-hub", "sub-1")).thenReturn(true);
        when(inviteStore.listNewestFirst("rust-hub")).thenReturn(List.of(invite().build()));
        when(userDirectory.byIds("rust-hub", List.of("sub-1")))
                .thenReturn(List.of(new UserDirectory.DirectoryUser("sub-1", null, "ada@example.org", null, null,
                        UserDirectory.MemberStatus.PRESENT)));

        // when
        var actual = sut.list("rust-hub");

        // then
        assertThat(actual.getFirst().creatorName()).isNull();
    }

    @Test
    void list_whenEveryLinkIsDead_returnsEmptyWithoutHittingTheDirectory() {
        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(inviteAccess.isOrganizer("rust-hub", "sub-1")).thenReturn(true);
        var revoked = invite().revokedAt(Instant.now()).build();
        var expired = invite().id(12L).expiresAt(Instant.now().minusSeconds(60)).build();
        when(inviteStore.listNewestFirst("rust-hub")).thenReturn(List.of(revoked, expired));

        // when
        var actual = sut.list("rust-hub");

        // then
        assertThat(actual).isEmpty();
        verify(userDirectory, never()).byIds(any(), any());
    }

    @Test
    void revoke_byCreator_softRevokes() {
        // given
        stubHub();
        stubAda();
        when(inviteStore.find("rust-hub", 11L)).thenReturn(Optional.of(invite().build()));

        // when
        sut.revoke("rust-hub", 11L);

        // then
        var captor = ArgumentCaptor.forClass(CommunityInvite.class);
        verify(inviteStore).update(captor.capture());
        assertThat(captor.getValue().id()).isEqualTo(11L);
        assertThat(captor.getValue().revokedAt()).isNotNull();
    }

    @Test
    void revoke_byOrganizer_onForeignLink() {
        // given
        stubHub();
        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("sub-2").displayName("Grace").build());
        when(inviteStore.find("rust-hub", 11L)).thenReturn(Optional.of(invite().build()));
        when(inviteAccess.isOrganizer("rust-hub", "sub-2")).thenReturn(true);

        // when
        sut.revoke("rust-hub", 11L);

        // then
        var captor = ArgumentCaptor.forClass(CommunityInvite.class);
        verify(inviteStore).update(captor.capture());
        assertThat(captor.getValue().revokedAt()).isNotNull();
    }

    @Test
    void revoke_byPlainMemberOnForeignLink_isForbidden() {
        // given
        stubHub();
        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("sub-2").displayName("Grace").build());
        when(inviteStore.find("rust-hub", 11L)).thenReturn(Optional.of(invite().build()));
        when(inviteAccess.isOrganizer("rust-hub", "sub-2")).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> sut.revoke("rust-hub", 11L)).isInstanceOf(ForbiddenException.class);
        verify(inviteStore, never()).update(any());
    }

    @Test
    void revoke_unknownId_isNotFound() {
        // given
        stubHub();
        when(inviteStore.find("rust-hub", 99L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.revoke("rust-hub", 99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void preview_revealsThePrivateHubsCardThroughAValidCode() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.HUB, "Rust Hub"));
        when(hubCards.card("rust-hub")).thenReturn(Optional.of(HubCard.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PRIVATE).tagline("For Rustaceans").memberCount(42L).badgeKey("badge/x.png")
                .accentColor("#1AA6A0").build()));
        when(mediaLinks.urlFor("badge/x.png")).thenReturn("https://cdn/x.png");
        when(userDirectory.byIds("rust-hub", List.of("sub-1")))
                .thenReturn(List.of(new UserDirectory.DirectoryUser("sub-1", "Ada", "ada@example.org", null, null,
                        UserDirectory.MemberStatus.PRESENT)));

        // when
        var actual = sut.preview("aB3xK9pQ2fZ", null);

        // then
        assertThat(actual).isEqualTo(InvitePreview.builder().id("rust-hub").name("Rust Hub").tagline("For Rustaceans")
                .memberCount(42L).badgeUrl("https://cdn/x.png").accentColor("#1AA6A0").inviterName("Ada")
                .kind(OrganizationKind.HUB).build());
    }

    @Test
    void preview_revealsThePublicHubsAddress() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.HUB, "Rust Hub"));
        when(hubCards.card("rust-hub")).thenReturn(Optional.of(HubCard.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("For Rustaceans").memberCount(42L).publicAddress("rust")
                .accentColor("#1AA6A0").build()));
        when(userDirectory.byIds("rust-hub", List.of("sub-1")))
                .thenReturn(List.of(new UserDirectory.DirectoryUser("sub-1", "Ada", "ada@example.org", null, null,
                        UserDirectory.MemberStatus.PRESENT)));

        // when
        var actual = sut.preview("aB3xK9pQ2fZ", null);

        // then
        assertThat(actual.id()).isEqualTo("rust-hub");
        assertThat(actual.address()).isEqualTo("rust");
    }

    @Test
    void preview_aHubWithoutACardIsAnsweredLikeAnUnknownCode() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.HUB, "Rust Hub"));
        when(hubCards.card("rust-hub")).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.preview("aB3xK9pQ2fZ", null)).isInstanceOf(NotFoundException.class)
                .hasMessage("Invite not found");
    }

    @Test
    void preview_ofACompanySaysItsNameAndTheCommunityTheLinkNames() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.ENTERPRISE, "Northwind"));
        when(communities.nameOfActive("rust-hub", "platform-guild")).thenReturn(Optional.of("Platform Guild"));
        when(userDirectory.byIds("rust-hub", List.of("sub-1"))).thenReturn(List.of(inviter(MemberStatus.PRESENT)));

        // when
        var actual = sut.preview("aB3xK9pQ2fZ", "platform-guild");

        // then
        assertThat(actual).isEqualTo(InvitePreview.builder().id("rust-hub").name("Northwind").inviterName("Ada")
                .kind(OrganizationKind.ENTERPRISE).communityName("Platform Guild").build());
        verifyNoInteractions(hubCards);
    }

    @Test
    void preview_ofACompanyLeavesOutACommunityThatIsNotOpenThere() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.ENTERPRISE, "Northwind"));
        when(communities.nameOfActive("rust-hub", "gone")).thenReturn(Optional.empty());

        // when / then
        assertThat(sut.preview("aB3xK9pQ2fZ", "gone").communityName()).isNull();
        assertThat(sut.preview("aB3xK9pQ2fZ", null).communityName()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = MemberStatus.class, names = "PRESENT", mode = EnumSource.Mode.EXCLUDE)
    void preview_namesOnlyAnInviterWhoIsStillThere(MemberStatus status) {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.ENTERPRISE, "Northwind"));
        when(userDirectory.byIds("rust-hub", List.of("sub-1"))).thenReturn(List.of(inviter(status)));

        // when / then
        assertThat(sut.preview("aB3xK9pQ2fZ", null).inviterName()).isNull();
    }

    @Test
    void preview_missingInviterProfile_yieldsNullName() {
        // given
        when(liveInvites.require("aB3xK9pQ2fZ")).thenReturn(live(OrganizationKind.HUB, "Rust Hub"));
        when(hubCards.card("rust-hub")).thenReturn(Optional.of(HubCard.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).memberCount(1L).build()));
        when(userDirectory.byIds("rust-hub", List.of("sub-1"))).thenReturn(List.of());

        // when / then
        assertThat(sut.preview("aB3xK9pQ2fZ", null).inviterName()).isNull();
        assertThat(sut.preview("aB3xK9pQ2fZ", null).badgeUrl()).isNull();
    }

    @Test
    void aHubThatBecameACompanyMeanwhileTakesNoLinkAndLosesNone() {

        // given
        stubHub();
        stubAda();
        when(inviteAccess.canInviteMembers("rust-hub", "sub-1")).thenReturn(true);
        when(registry.lockMembership("rust-hub"))
                .thenReturn(Organization.builder().id("rust-hub").kind(OrganizationKind.ENTERPRISE).build());

        // when / then
        assertThatThrownBy(() -> sut.create("rust-hub", new CreateInviteRequest(null, null)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "INVITES_HUB_ONLY");
        assertThatThrownBy(() -> sut.revoke("rust-hub", 11L)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "INVITES_HUB_ONLY");
        verifyNoInteractions(inviteStore);
    }
}

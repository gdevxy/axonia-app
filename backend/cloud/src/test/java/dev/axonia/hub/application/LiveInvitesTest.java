package dev.axonia.hub.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.axonia.community.api.Memberships;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.CompanySpace;
import dev.axonia.identity.api.MemberPresence;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LiveInvitesTest {

    private static final Instant NOW = Instant.parse("2026-12-31T09:00:00Z");

    private final CommunityInviteStore inviteStore = mock(CommunityInviteStore.class);
    private final Organizations organizations = mock(Organizations.class);
    private final CompanySpaces companySpaces = mock(CompanySpaces.class);
    private final Memberships memberships = mock(Memberships.class);
    private final MemberPresence presence = mock(MemberPresence.class);
    private final LiveInvites sut = new LiveInvites(inviteStore, organizations, companySpaces, memberships, presence,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aLinkIntoAHubIsLive() {

        // given
        stored(invite());
        organization(OrganizationKind.HUB, OrganizationLifecycleState.ACTIVE);

        // when
        var actual = sut.require("code");

        // then
        assertThat(actual.invite()).isEqualTo(invite().build());
        assertThat(actual.organization().id()).isEqualTo("northwind");
    }

    @Test
    void aLinkIntoACompanyIsLiveWhileItsLinksAreOn() {

        // given
        stored(invite());
        organization(OrganizationKind.ENTERPRISE, OrganizationLifecycleState.ACTIVE);
        when(companySpaces.of("northwind")).thenReturn(CompanySpace.OPENED_BY_A_PERSON);

        // when / then
        assertThat(sut.require("code").organization().kind()).isEqualTo(OrganizationKind.ENTERPRISE);
    }

    @Test
    void aCompanyWithItsLinksOffAnswersLikeAnUnknownCode() {

        // given
        stored(invite());
        organization(OrganizationKind.ENTERPRISE, OrganizationLifecycleState.ACTIVE);
        when(companySpaces.of("northwind")).thenReturn(CompanySpace.PROVISIONED);

        // when / then
        assertUnknown();
    }

    @ParameterizedTest
    @EnumSource(value = OrganizationLifecycleState.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
    void anOrganizationThatIsNotActiveAnswersLikeAnUnknownCode(OrganizationLifecycleState state) {

        // given
        stored(invite());
        organization(OrganizationKind.HUB, state);

        // when / then
        assertUnknown();
    }

    @Test
    void aDeadLinkAnswersLikeAnUnknownCode() {

        assertUnknown();

        stored(invite().revokedAt(NOW));
        assertUnknown();

        stored(invite().expiresAt(NOW));
        assertUnknown();

        stored(invite().maxUses(1).useCount(1));
        assertUnknown();

        stored(invite());
        assertUnknown();
    }

    @Test
    void aHubsLinkThatIsUsedUpIsLiveForItsMembers() {

        // given
        stored(invite().maxUses(1).useCount(1));
        organization(OrganizationKind.HUB, OrganizationLifecycleState.ACTIVE);
        when(memberships.communityIdsOf("northwind", "alice")).thenReturn(List.of(1L));

        // when / then
        assertThat(sut.requireFor("code", "alice").organization().id()).isEqualTo("northwind");
        assertThatThrownBy(() -> sut.requireFor("code", "bob")).isInstanceOf(NotFoundException.class)
                .hasMessage("Invite not found");
    }

    private void assertUnknown() {
        assertThatThrownBy(() -> sut.require("code")).isInstanceOf(NotFoundException.class)
                .hasMessage("Invite not found");
    }

    private void stored(CommunityInvite.CommunityInviteBuilder invite) {
        when(inviteStore.findByCode("code")).thenReturn(Optional.of(invite.build()));
    }

    private void organization(OrganizationKind kind, OrganizationLifecycleState state) {
        when(organizations.byId("northwind")).thenReturn(Optional
                .of(Organization.builder().id("northwind").name("Northwind").kind(kind).lifecycleState(state).build()));
    }

    private static CommunityInvite.CommunityInviteBuilder invite() {
        return CommunityInvite.builder().id(1L).organizationId("northwind").code("code").createdBy("sub-1").useCount(0);
    }
}

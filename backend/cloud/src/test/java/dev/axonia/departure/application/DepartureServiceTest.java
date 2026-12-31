package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.access.application.CreateRoleBindingRequest;
import dev.axonia.access.application.RoleBindingService;
import dev.axonia.departure.domain.MembershipState;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.identity.application.MyOrganizationsService;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every way a membership ends and starts again, asked as the site asks it. */
class DepartureServiceTest extends DepartureTestSupport {

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private MemberReturn memberReturn;

    @Autowired
    private RoleBindingService roleBindings;

    @Autowired
    private MyOrganizationsService myOrganizations;

    @Test
    void removingEndsBindingsCommunitiesAndProfile() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);

        // when
        removals.remove(ALICE, false);

        // then
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(communities(company, ALICE)).isZero();
        assertThat(active(company, ALICE)).isFalse();
        verify(identityOrganizations).removeMember(company, ALICE);
    }

    @Test
    void removingEndsMentoring() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        asOwner("INSERT INTO mentoring_pairing (organization_id, community_id, mentor_user_id, mentee_user_id, "
                + "started_at, visibility) SELECT organization_id, id, '%s', '%s', now(), 'SHOWN' FROM communities "
                        .formatted(OLIVIA, ALICE)
                + "WHERE organization_id = '%s'".formatted(company));
        signInTo(company, OLIVIA);

        // when
        removals.remove(ALICE, false);

        // then
        assertThat(
                countAsOwner("SELECT count(*) FROM mentoring_pairing WHERE organization_id = '%s' ".formatted(company)
                        + "AND ended_at IS NULL"))
                .isZero();
        assertThat(rows("mentoring_pairing", "mentee_user_id", company, ALICE)).isOne();
    }

    /** The second call also repeats what the identity provider may have missed the first time. */
    @Test
    void removingTwiceIsQuiet() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);
        doThrow(new IllegalStateException("kc down")).doNothing().when(identityOrganizations).removeMember(company,
                ALICE);

        // when
        removals.remove(ALICE, false);
        removals.remove(ALICE, false);

        // then
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
        verify(identityOrganizations, times(2)).removeMember(company, ALICE);
    }

    @Test
    void theLastOwnerIsNotRemoved() throws SQLException {

        // given - Bob owns the company through a group, which nobody can count on staying
        var company = company();
        profile(company, BOB);
        asOwner("INSERT INTO role_binding (organization_id, subject_type, subject_id, role_id, created_at, "
                + "updated_at, version) SELECT organization_id, 'GROUP', 'owners', id, now(), now(), 0 FROM role "
                + "WHERE organization_id = '%s' AND name = 'Owner'".formatted(company));
        signInWithGroup(company, BOB, connectionOf(company) + ":owners");

        // when / then
        assertThat(removals.standingOf(OLIVIA).lastOwner()).isTrue();
        assertThatThrownBy(() -> removals.remove(OLIVIA, false)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("last_owner");
        assertThat(ownersOf(company, OLIVIA)).containsExactly(OLIVIA);
    }

    @Test
    void anOwnerDoesNotRemoveThemselves() throws SQLException {

        // given
        var company = company();
        owner(company, BOB);
        signInTo(company, OLIVIA);

        // when / then
        assertThatThrownBy(() -> removals.remove(OLIVIA, false)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("cannot_remove_self");
    }

    @Test
    void aDirectoryManagedPersonIsRefused() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        asOwner("UPDATE identity_user SET external_id = 'entra-1' WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));
        directoryKey(company);
        signInTo(company, OLIVIA);

        // when / then
        assertThat(removals.standingOf(ALICE).directoryManaged()).isTrue();
        assertThatThrownBy(() -> removals.remove(ALICE, false)).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("managed_by_directory");
        assertThat(active(company, ALICE)).isTrue();
        signInTo(company, ALICE);
        assertThatThrownBy(removals::leave).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("managed_by_directory");
    }

    /** A company login writes no {@code external_id}, however the row arrived. */
    @Test
    void aPersonWhoOnlySignsInThroughACompanyLoginIsRemoved() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        asOwner("UPDATE identity_user SET arrival = 'SYNCED' WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));
        signInTo(company, OLIVIA);

        // when
        removals.remove(ALICE, false);

        // then
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
    }

    @Test
    void aMemberWithoutTheOwnerRoleIsRefused() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        member(company, BOB);
        signInTo(company, BOB);

        // when / then
        assertThatThrownBy(() -> removals.remove(ALICE, false)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> removals.letBackIn(ALICE)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> removals.standingOf(ALICE)).isInstanceOf(ForbiddenException.class);
        assertThat(active(company, ALICE)).isTrue();
    }

    @Test
    void somebodyTheOrganizationDoesNotKnowIsNotFound() throws SQLException {

        // given
        var company = company();
        signInTo(company, OLIVIA);

        // when / then
        assertThatThrownBy(() -> removals.standingOf("stranger")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> removals.remove("stranger", false)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> removals.letBackIn("stranger")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void leavingLeavesNoBlock() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, ALICE);

        // when
        removals.leave();
        removals.leave();

        // then
        assertThat(departures(company, ALICE, "LEFT")).isOne();
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(communities(company, ALICE)).isZero();
        assertThat(active(company, ALICE)).isFalse();
        verify(identityOrganizations).removeMember(company, ALICE);
        signInTo(company, OLIVIA);
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.LEFT);
    }

    @Test
    void theLastOwnerCannotLeave() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);

        // when / then
        assertThatThrownBy(removals::leave).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("last_owner");
        assertThat(departures(company, OLIVIA, "LEFT")).isZero();
        verify(identityOrganizations, never()).removeMember(any(), any());
    }

    @Test
    void aHubIsLeftThroughItsCommunity() throws SQLException {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);

        // when / then
        assertThatThrownBy(removals::leave).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("COMMUNITY_MEMBERSHIP");
    }

    @Test
    void lettingBackInReturnsTheSamePerson() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        var profileId = countAsOwner("SELECT id FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);

        // when
        removals.letBackIn(ALICE);
        removals.letBackIn(ALICE);

        // then
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.PRESENT);
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(active(company, ALICE)).isTrue();
        assertThat(countAsOwner("SELECT id FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE))).isEqualTo(profileId);
        verify(identityOrganizations, times(2)).addMember("kc-org", ALICE);
    }

    /** Two Owners let the same person in. The second one's turn comes when the departure is over. */
    @Test
    void lettingBackInWorksInACompanyWithoutAMemberRole() throws SQLException {

        // given
        var company = company();
        profile(company, ALICE);
        asOwner("DELETE FROM role WHERE organization_id = '%s' AND name = 'Member'".formatted(company));
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);

        // when
        removals.letBackIn(ALICE);

        // then
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.PRESENT);
        assertThat(bindings(company, ALICE)).isZero();
    }

    @Test
    void theSecondOfTwoOwnersFindsNothingToEnd() throws SQLException {

        // given
        var company = company();
        profile(company, ALICE);

        // when
        OrganizationScope.runAs(company, () -> memberReturn.letBackIn(company, ALICE));

        // then
        assertThat(bindings(company, ALICE)).isZero();
    }

    /** The recorded departure goes last, so somebody the identity provider did not take back is still out. */
    @Test
    void aFailedIdentityStepLeavesThePersonOut() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        doThrow(new IllegalStateException("kc down")).when(identityOrganizations).addMember("kc-org", ALICE);

        // when / then
        assertThatThrownBy(() -> removals.letBackIn(ALICE)).isInstanceOf(IllegalStateException.class);
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.REMOVED);
    }

    @Test
    void aProvisionedCompanyCanRemoveToo() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);

        // when
        var before = removals.standingOf(ALICE);
        removals.remove(ALICE, true);

        // then
        assertThat(before.state()).isEqualTo(MembershipState.PRESENT);
        assertThat(before.resettableInvites()).isFalse();
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.REMOVED);
    }

    @Test
    void aRoleIsNotGrantedToSomebodyWhoIsOut() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        var ownerRole = countAsOwner(
                "SELECT id FROM role WHERE organization_id = '%s' AND name = 'Owner'".formatted(company));
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);

        // when / then
        assertThatThrownBy(() -> roleBindings.create(new CreateRoleBindingRequest("USER", ALICE, ownerRole, "Alice")))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("not_a_member");
        removals.letBackIn(ALICE);
        roleBindings.create(new CreateRoleBindingRequest("USER", ALICE, ownerRole, "Alice"));
        assertThat(ownersOf(company, ALICE)).containsExactly(ALICE);
    }

    /** The identity provider may still list the company for a while, or for good if telling it failed. */
    @Test
    void aCompanyThePersonIsOutOfIsNotOfferedToThem() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        when(membershipSource.membershipsFor(ALICE))
                .thenReturn(List.of(new OrganizationMembership(company, "Northwind")));
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);

        // when
        signInTo(null, ALICE);

        // then
        assertThat(myOrganizations.myOrganizations()).isEmpty();
    }

    private static String connectionOf(String company) throws SQLException {

        var alias = company + "-sso";
        asOwner("INSERT INTO sso_connection (organization_id, protocol, provider, health, oidc_secret_expiry, "
                + "display_name, status, email_domains, keycloak_idp_alias, created_at, updated_at, version) VALUES ('"
                + company + "', 'OIDC', 'GENERIC_OIDC', 'UNKNOWN', 'UNKNOWN', 'Northwind', 'ENABLED', '', '" + alias
                + "', now(), now(), 0)");
        return alias;
    }

    private static void signInWithGroup(String organizationId, String subject, String group) {

        var jwt = Jwt.withTokenValue("token-" + subject).header("alg", "none").subject(subject)
                .claim("org", organizationId).claim("groups", List.of(group)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}

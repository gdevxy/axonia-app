package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.departure.domain.MembershipState;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.application.MyOrganizationsService;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What a directory switching somebody off and on does, pushed over SCIM as a directory pushes it. */
class DirectoryDepartureTest extends DirectoryTestSupport {

    @Autowired
    private MyOrganizationsService myOrganizations;

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private IdentityCatchUpSweep sweep;

    @Autowired
    private IdentityReturn identityReturn;

    @Test
    void switchingOffEndsTheMembershipAndKeepsRolesAndCommunities() throws SQLException {

        // when
        assertThat(switched(ALICE, false)).hasStatus(200);

        // then
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
        assertThat(bindings(company, ALICE)).isOne();
        assertThat(communities(company, ALICE)).isOne();
        verify(identityOrganizations).removeMember(company, ALICE);
        assertThat(me(ALICE)).hasStatus(403).bodyJson().extractingPath("$.code").isEqualTo("membership_ended");
        signInTo(null, ALICE);
        assertThat(myOrganizations.myOrganizations()).isEmpty();
    }

    @Test
    void switchingOffLeavesNothingToBeTold() throws SQLException {

        // given
        asOwner("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at) "
                + "VALUES ('%s', '%s', 'Backend Guild', now())".formatted(company, ALICE));

        // when
        switched(ALICE, false);

        // then
        assertThat(rows("company_space_notice", "subject", company, ALICE)).isZero();
    }

    @Test
    void deletingSomebodyInTheDirectorySwitchesThemOff() throws SQLException {

        // when
        assertThat(scim(HttpMethod.DELETE, "/" + scimIdOf(ALICE), null)).hasStatus(204);

        // then
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
    }

    @Test
    void switchingOnAgainBringsEverythingBack() throws SQLException {

        // given
        switched(ALICE, false);

        // when
        switched(ALICE, true);

        // then
        assertThat(rows("organization_departure", "subject", company, ALICE)).isZero();
        assertThat(rows("organization_return", "subject", company, ALICE)).isZero();
        assertThat(bindings(company, ALICE)).isOne();
        verify(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(me(ALICE)).hasStatus(200);
        signInTo(null, ALICE);
        assertThat(myOrganizations.myOrganizations()).hasSize(1);
    }

    @Test
    void aWriteThatChangesNothingTellsTheIdentityProviderNothing() throws SQLException {

        // when
        switched(ALICE, true);

        // then
        verify(identityOrganizations, never()).addMember("kc-org", ALICE);
        assertThat(rows("organization_return", "subject", company, ALICE)).isZero();
    }

    @Test
    void anOwnersRemovalStandsThroughOffAndOn() throws SQLException {

        // given
        member(company, BOB);
        signInTo(company, OLIVIA);
        removals.remove(BOB, false);
        managed(BOB);

        // when
        switched(BOB, true);
        switched(BOB, false);
        assertThat(departures(company, BOB, "REMOVED")).isOne();
        switched(BOB, true);

        // then
        assertThat(departures(company, BOB, "REMOVED")).isOne();
        verify(identityOrganizations, never()).addMember("kc-org", BOB);
        assertThat(me(BOB)).hasStatus(403);
    }

    @Test
    void somebodyWhoLeftIsBackOnceTheDirectorySwitchesThemOn() throws SQLException {

        // given
        member(company, BOB);
        signInTo(company, BOB);
        removals.leave();
        managed(BOB);

        // when
        switched(BOB, false);
        assertThat(departures(company, BOB, "DIRECTORY")).isOne();
        switched(BOB, true);

        // then
        assertThat(rows("organization_departure", "subject", company, BOB)).isZero();
        assertThat(me(BOB)).hasStatus(200);
    }

    @Test
    void onlyTheDirectoryLetsThemBackIn() throws SQLException {

        // given
        switched(ALICE, false);
        signInTo(company, OLIVIA);

        // when / then
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.SWITCHED_OFF);
        assertRefused(() -> removals.letBackIn(ALICE));
        assertRefused(() -> removals.remove(ALICE, false));
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
    }

    /** A profile still says so where no departure does, for one an instance that records none switched off. */
    @Test
    void aProfileTheDirectorySwitchedOffSaysSoWithoutARecord() throws SQLException {

        // given
        off(ALICE);
        signInTo(company, OLIVIA);

        // when / then
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.SWITCHED_OFF);
        assertRefused(() -> removals.letBackIn(ALICE));
        switched(ALICE, false);
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
    }

    @Test
    void somebodyWithoutADirectoryWhoseProfileIsOffIsLetBackIn() throws SQLException {

        // given
        member(company, BOB);
        off(BOB);
        assertThat(me(BOB)).hasStatus(403);
        signInTo(company, OLIVIA);
        assertThat(removals.standingOf(BOB).state()).isEqualTo(MembershipState.LEFT);

        // when
        removals.letBackIn(BOB);

        // then
        assertThat(removals.standingOf(BOB).state()).isEqualTo(MembershipState.PRESENT);
        assertThat(me(BOB)).hasStatus(200);
    }

    @Test
    void somebodyWhoseProfileIsOffJoinsAHubAgain() throws SQLException {

        // given
        var hub = hub(HubVisibility.PUBLIC);
        profile(hub, BOB);
        asOwner("UPDATE identity_user SET active = false WHERE organization_id = '%s' AND user_id = '%s'".formatted(hub,
                BOB));
        signInTo(null, BOB);

        // when
        hubService.join(hub);

        // then
        assertThat(active(hub, BOB)).isTrue();
        assertThat(communities(hub, BOB)).isOne();
    }

    @Test
    void joiningNeverUndoesWhatADirectoryDecided() throws SQLException {

        // given
        var hub = hub(HubVisibility.PUBLIC);
        profile(hub, BOB);
        asOwner("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) VALUES ('%s', '%s', "
                .formatted(hub, BOB) + "'DIRECTORY', now())");
        signInTo(null, BOB);

        // when / then
        assertRefused(() -> hubService.join(hub));
        assertThat(departures(hub, BOB, "DIRECTORY")).isOne();
    }

    @Test
    void somebodySwitchedOffBeforeTheirFirstSignInIsRefusedFromTheFirstRequestOn() throws SQLException {

        // given
        var pushed = scim(HttpMethod.POST, "", """
                {"userName":"%1$s@example.test","externalId":"directory-bob","displayName":"Bob","active":false}
                """.formatted(BOB));
        assertThat(pushed).hasStatus(201);

        // when / then
        assertThat(me(BOB)).hasStatus(403);
        assertThat(me(BOB)).hasStatus(403);
        assertThat(departures(company, BOB, "DIRECTORY")).isOne();
        verify(identityOrganizations).removeMember(company, BOB);
        switched(BOB, true);
        assertThat(me(BOB)).hasStatus(200);
        assertThat(rows("identity_user", "user_id", company, BOB)).isOne();
        verify(identityOrganizations).addMember("kc-org", BOB);
    }

    @Test
    void aReturnTheIdentityProviderMissedIsRepeatedUntilItIsTaken() throws SQLException {

        // given
        switched(ALICE, false);
        doThrow(new IllegalStateException("kc down")).when(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(switched(ALICE, true)).hasStatus(200);
        assertThat(rows("organization_return", "subject", company, ALICE)).isOne();

        // when
        sweep.tick();
        assertThat(rows("organization_return", "subject", company, ALICE)).isOne();
        doNothing().when(identityOrganizations).addMember("kc-org", ALICE);
        sweep.tick();

        // then
        assertThat(rows("organization_return", "subject", company, ALICE)).isZero();
    }

    @Test
    void aReturnOfSomebodyWithoutAnAccountIsSettled() throws SQLException {

        // given
        switched(ALICE, false);
        doThrow(new ConflictException("account_gone", "No account.")).when(identityOrganizations).addMember("kc-org",
                ALICE);

        // when
        switched(ALICE, true);

        // then
        assertThat(rows("organization_return", "subject", company, ALICE)).isZero();
    }

    @Test
    void theLatestDecisionStandsWhereTheIdentityProviderMissedTheOneBefore() throws SQLException {

        // given
        switched(ALICE, false);
        doThrow(new IllegalStateException("kc down")).when(identityOrganizations).ensureHubOrganization(company,
                "Northwind");
        switched(ALICE, true);
        clearInvocations(identityOrganizations);

        // when
        switched(ALICE, false);

        // then
        assertThat(rows("organization_return", "subject", company, ALICE)).isZero();
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
        verify(identityOrganizations).removeMember(company, ALICE);
        verify(identityOrganizations, never()).addMember("kc-org", ALICE);
    }

    @Test
    void aReturnNoLongerDueAddsNobody() {

        // when
        OrganizationScope.runAs(company, () -> identityReturn.catchUp(company, ALICE));

        // then
        verify(identityOrganizations, never()).addMember("kc-org", ALICE);
    }

    @Test
    void removalAndReturnReachTheIdentityProviderInTheirOrder() throws SQLException {

        // when
        switched(ALICE, false);
        switched(ALICE, true);
        switched(ALICE, false);

        // then
        var order = inOrder(identityOrganizations);
        order.verify(identityOrganizations).removeMember(company, ALICE);
        order.verify(identityOrganizations).addMember("kc-org", ALICE);
        order.verify(identityOrganizations).removeMember(company, ALICE);
    }

    @Test
    void anOwnerWhoIsSwitchedOffIsNoOtherOwner() throws SQLException {

        // given
        owner(company, ALICE);
        switched(ALICE, false);
        signInTo(company, OLIVIA);

        // when / then
        assertThat(removals.standingOf(OLIVIA).lastOwner()).isTrue();
        assertThatThrownBy(removals::leave).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("last_owner");
        switched(ALICE, true);
        signInTo(company, OLIVIA);
        assertThat(removals.standingOf(OLIVIA).lastOwner()).isFalse();
    }

    @Test
    void theDirectoryIsNeverRefusedTheLastOwner() throws SQLException {

        // given
        managed(OLIVIA);

        // when / then
        assertThat(switched(OLIVIA, false)).hasStatus(200);
        assertThat(departures(company, OLIVIA, "DIRECTORY")).isOne();
        assertThat(ownersOf(company, OLIVIA)).containsExactly(OLIVIA);
    }

    @Test
    void erasingTheirAccountEndsTheirRolesAndTheCompanyKeepsItsRows() throws SQLException {

        // given
        switched(ALICE, false);
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google"));
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(rows("identity_user", "user_id", company, ALICE)).isOne();
        assertThat(communities(company, ALICE)).isOne();
        verify(identityAccounts).deleteAccount(ALICE);
    }
}

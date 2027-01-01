package dev.axonia.hub.application;

import java.io.UnsupportedEncodingException;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.ResourceAccessException;

import dev.axonia.access.api.Permission;
import dev.axonia.community.application.CommunityService;
import dev.axonia.community.application.MembershipService;
import dev.axonia.community.application.UpdateCommunityRequest;
import dev.axonia.hub.application.port.out.OwnedSpaces;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.hub.domain.InviteAccess;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** A community becomes a company, asked as the site asks it and connected as {@code axonia_app}. */
@ExtendWith(OutputCaptureExtension.class)
class CommunityConversionIntegrationTest extends ConversionTestSupport {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private CommunityService communityService;

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private OwnedSpaces ownedSpaces;

    @Test
    void theOwnerSeesWhoComesAlongNewestFirst() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        asOwner("UPDATE memberships SET joined_at = now() + interval '1 hour' WHERE organization_id = '%s' "
                .formatted(id) + "AND user_id = '%s'".formatted(ALICE));
        asOwner("DELETE FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'".formatted(id, BOB));
        asOwner("UPDATE role_binding SET subject_label = 'Bob Label' WHERE organization_id = '%s' ".formatted(id)
                + "AND subject_id = '%s'".formatted(BOB));

        // when
        var actual = conversion.preview(id);

        // then
        assertThat(actual.communityName()).isEqualTo(communityName(id));
        assertThat(actual.visibility()).isEqualTo(HubVisibility.PUBLIC);
        assertThat(actual.members()).extracting(CommunityMember::userId).containsExactly(ALICE, BOB, OLIVIA);
        assertThat(actual.members()).extracting(CommunityMember::displayName).containsExactly(ALICE, "Bob Label",
                OLIVIA);
        assertThat(actual.members()).extracting(CommunityMember::owner).containsExactly(false, false, true);
        assertThat(actual.members()).extracting(CommunityMember::joinedAt).doesNotContainNull();
    }

    @Test
    void theKindAndNameChangeAndTheIdDoesNot() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        clearInvocations(identityOrganizations);

        // when
        var actual = conversion.convert(id, new ConversionRequest("  Northwind ", membersSeen(id), Set.of()));

        // then
        assertThat(actual).isEqualTo(new OpenedCompany(id, NORTHWIND, id));
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        verify(identityOrganizations).renameHubOrganization(id, NORTHWIND);
        verify(identityOrganizations, never()).removeMember(any(), any());
    }

    @Test
    void theCommunityKeepsItsNameSlugSessionsAndLibrary() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        aSessionAndAnArtifactIn(id);
        var name = communityName(id);
        var before = rowsPerTable(id);
        assertThat(before).containsKeys("community_session", "artifact", "memberships");

        // when
        convert(id);

        // then
        assertThat(communityName(id)).isEqualTo(name);
        var after = rowsPerTable(id);
        assertThat(after).containsEntry("company_space", 1L).containsEntry("company_space_notice", 2L)
                .doesNotContainKeys("hub_card", "community_invite");
        before.remove("hub_card");
        assertThat(after).containsAllEntriesOf(before).hasSize(before.size() + 2);
        mvc.get().uri("/axonia/communities/{slug}", id).with(signedIn(id, ALICE)).assertThat().hasStatusOk();
    }

    @Test
    void itLeavesDiscoverAndItsAddress() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var address = OrganizationScope.runAs(id,
                () -> jdbc.queryForObject("SELECT public_address FROM hub_card WHERE organization_id = :id",
                        Map.of("id", id), String.class));
        var name = communityName(id);

        // when
        convert(id);
        SecurityContextHolder.clearContext();

        // then
        var listed = mvc.get().uri("/public/hubs?q={name}", name).with(anonymous());
        listed.assertThat().hasStatusOk().bodyText().doesNotContain(id, address, NORTHWIND);
        assertAnswersAlike("/public/hubs/{address}", id, "unknown-id");
        assertAnswersAlike("/public/hubs/{address}", address, "unknown-address");
        signInTo(null, "departure-carol");
        assertThatThrownBy(() -> hubService.join(id)).isInstanceOf(NotFoundException.class);
        verify(identityOrganizations, never()).addMember(any(), eq("departure-carol"));
    }

    @Test
    void everyOldLinkIsDead() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var open = inviteService.create(id, new CreateInviteRequest(null, null));
        var revoked = inviteService.create(id, new CreateInviteRequest(7, 1));
        inviteService.revoke(id, revoked.id());

        // when
        convert(id);

        // then
        assertThat(rows("community_invite", "created_by", id, OLIVIA)).isZero();
        assertAnswersAlike("/public/invites/{code}", open.code(), "aB3xK9pQ2fZ");
        for (var somebody : List.of(ALICE, "departure-carol")) {
            signInTo(null, somebody);
            assertThatThrownBy(() -> acceptance.accept(open.code(), null)).isInstanceOf(NotFoundException.class)
                    .hasMessage("Invite not found");
        }
        signInTo(id, OLIVIA);
        assertThat(invites.link()).isEmpty();
        assertThat(invites.linkOrNew().code()).isNotEqualTo(open.code());
    }

    @Test
    void markedPeopleAreOut() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        convert(id, ALICE);

        // then
        assertThat(departures(id, ALICE, "REMOVED")).isOne();
        assertThat(bindings(id, ALICE)).isZero();
        assertThat(communities(id, ALICE)).isZero();
        assertThat(noticesOf(id, ALICE)).isZero();
        assertThat(communities(id, BOB)).isOne();
        verify(identityOrganizations).removeMember(id, ALICE);
        verify(identityOrganizations, never()).removeMember(id, BOB);
        mvc.get().uri("/axonia/communities/{slug}", id).with(signedIn(id, ALICE)).assertThat().hasStatus(403);
        signInTo(id, OLIVIA);
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void somebodyMarkedWhoLeftSinceIsKeptOutToo() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);
        leave(id, ALICE);

        // when
        convertSeeing(id, seen, ALICE);

        // then
        assertThat(departures(id, ALICE, "REMOVED")).isOne();
    }

    @Test
    void somebodyMarkedWhomNobodyHereKnowsLeavesNoTrace() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = new HashSet<>(membersSeen(id));
        seen.add("departure-nobody");

        // when
        convertSeeing(id, seen, "departure-nobody");

        // then
        assertThat(rows("identity_user", "user_id", id, "departure-nobody")).isZero();
        assertThat(departures(id, "departure-nobody", "REMOVED")).isZero();
    }

    @Test
    void theOwnerHoldsEveryCompanyPermission() throws SQLException {

        // given
        var founded = openedCompany();
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        convert(id);

        // then
        assertThat(permissionsOfTheOwner(id)).containsExactlyInAnyOrderElementsOf(permissionsOfTheOwner(founded))
                .contains(InviteAccess.WRITE.code(), Permission.ROLE_WRITE.code());
        assertThat(roleTexts(id)).isEqualTo(roleTexts(founded));
        assertThat(ownersOf(id, OLIVIA, ALICE, BOB)).containsExactly(OLIVIA);
    }

    @Test
    void aFailureChangesNothing() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        inviteService.create(id, new CreateInviteRequest(null, null));
        var seen = membersSeen(id);
        var before = rowsPerTable(id);
        asOwner("INSERT INTO company_space (organization_id, opened_by_person, invite_links, created_at, updated_at) "
                + "VALUES ('%s', false, false, now(), now())".formatted(id));
        clearInvocations(identityOrganizations);

        // when / then
        assertThatThrownBy(() -> convertSeeing(id, seen, ALICE)).isInstanceOf(RuntimeException.class);
        asOwner("DELETE FROM company_space WHERE organization_id = '%s'".formatted(id));
        assertThat(rowsPerTable(id)).isEqualTo(before);
        assertThat(isACommunity(id)).isTrue();
        assertThat(memberCount(id)).isEqualTo(3);
        verify(identityOrganizations, never()).renameHubOrganization(any(), any());
        verify(identityOrganizations, never()).removeMember(any(), any());
    }

    @Test
    void membersTheIdentityProviderCannotListChangeNothing(CapturedOutput output) throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);
        var before = rowsPerTable(id);
        when(identityOrganizations.memberSubjects(id)).thenThrow(new ResourceAccessException("down"));

        // when
        var actual = mvc.post().uri("/axonia/hubs/{id}/conversion", id).with(signedIn(id, OLIVIA))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"companyName":"Northwind","seen":["%s"],"removed":["%s"]}
                        """.formatted(String.join("\",\"", seen), ALICE)).exchange();

        // then
        assertThat(actual).hasStatus(502).bodyJson().doesNotHavePath("$.code");
        assertThat(output.getAll().split("could not say who belongs to Organization '" + id, -1)).hasSize(2);
        assertThat(rowsPerTable(id)).isEqualTo(before);
        assertThat(isACommunity(id)).isTrue();
    }

    @Test
    void anIdentityProviderThatMissesTheOutcomeUndoesNothing() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        doThrow(new ResourceAccessException("down")).when(identityOrganizations).renameHubOrganization(any(), any());
        doThrow(new ResourceAccessException("down")).when(identityOrganizations).removeMember(any(), any());

        // when
        convert(id, ALICE);

        // then
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(countAsOwner("SELECT count(*) FROM organization_departure WHERE identity_pending "
                + "AND organization_id = '%s' AND subject = '%s'".formatted(id, ALICE))).isOne();
    }

    @Test
    void somebodyWhoJoinedAfterTheListWasReadStopsIt() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var seen = membersSeen(id);
        when(identityOrganizations.memberSubjects(id)).thenAnswer(_ -> {
            member(id, "departure-carol");
            return List.of(OLIVIA, ALICE, BOB);
        });

        // when / then
        assertThatThrownBy(() -> convertSeeing(id, seen, ALICE)).isInstanceOfSatisfying(MembersChangedException.class,
                changed -> assertThat(changed.getMembers()).extracting(CommunityMember::userId)
                        .containsExactlyInAnyOrder("departure-carol", OLIVIA, ALICE, BOB));
        assertThat(isACommunity(id)).isTrue();
        assertThat(communities(id, ALICE)).isOne();
        assertThat(communities(id, "departure-carol")).isOne();
    }

    @Test
    void somebodyWhoJoinedAfterTheListWasReadAnswersWithTheNewList() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);

        // when
        var actual = mvc.post().uri("/axonia/hubs/{id}/conversion", id).with(signedIn(id, OLIVIA))
                .contentType("application/json")
                .content("{\"companyName\":\"Northwind\",\"seen\":[\"%s\",\"%s\"],\"removed\":[]}".formatted(OLIVIA,
                        ALICE));

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("members_changed");
        actual.assertThat().bodyJson().extractingPath("$.members[*].userId").asArray().containsExactlyInAnyOrder(OLIVIA,
                ALICE, BOB);
        assertThat(isACommunity(id)).isTrue();
    }

    @Test
    void theOwnerSendsTheWholeListBackAndIsToldNothingAfterwards() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        assertThat(membersSeen(id)).containsExactlyInAnyOrder(OLIVIA, ALICE, BOB);

        // when
        var converted = mvc.post().uri("/axonia/hubs/{id}/conversion", id).with(signedIn(id, OLIVIA))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"companyName":" Northwind ","seen":["%s","%s","%s"],"removed":[]}
                        """.formatted(OLIVIA, ALICE, BOB)).exchange();
        var toldToTheOwner = mvc.get().uri("/axonia/companies/current/notice").with(signedIn(id, OLIVIA)).exchange();
        var toldToAlice = mvc.get().uri("/axonia/companies/current/notice").with(signedIn(id, ALICE)).exchange();

        // then
        assertThat(converted).hasStatusOk().bodyJson().extractingPath("$.name").isEqualTo(NORTHWIND);
        assertThat(toldToTheOwner).hasStatusOk().bodyJson().isStrictlyEqualTo("{\"notice\":null}");
        assertThat(toldToAlice).hasStatusOk().bodyJson().extractingPath("$.notice.companyName").isEqualTo(NORTHWIND);
    }

    @Test
    void onlyAnOwnerConverts() throws SQLException {

        // given
        var other = hub(HubVisibility.PUBLIC);
        var id = communityOfThree(HubVisibility.PUBLIC);
        var request = new ConversionRequest(NORTHWIND, membersSeen(id), Set.of());

        // when / then
        signInTo(id, ALICE);
        assertThatThrownBy(() -> conversion.preview(id)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> conversion.convert(id, request)).isInstanceOf(ForbiddenException.class);
        signInTo(other, OLIVIA);
        assertThatThrownBy(() -> conversion.preview(id)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> conversion.convert(id, request)).isInstanceOf(NotFoundException.class);
        assertThat(isACommunity(id)).isTrue();
        verify(identityOrganizations, never()).memberSubjects(any());
    }

    @Test
    void whatIsRemovedWasSeenAndIsNotTheCaller() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when / then
        assertThatThrownBy(() -> convertSeeing(id, Set.of(OLIVIA, BOB), ALICE)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> convertSeeing(id, Set.of(OLIVIA, ALICE, BOB), OLIVIA))
                .isInstanceOf(ValidationException.class);
        assertThat(isACommunity(id)).isTrue();
    }

    @Test
    void convertingTwiceIsRefused() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);
        convertSeeing(id, seen);

        // when / then
        assertThatThrownBy(() -> convertSeeing(id, seen)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> conversion.preview(id)).isInstanceOf(NotFoundException.class);
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
    }

    @Test
    void itCountsAsOpenedByAPerson() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var owned = ownedSpaces.countOf(OLIVIA);

        // when
        convert(id);

        // then
        assertThat(companies.current()).isEqualTo(new CompanyState(true, true, false, false));
        assertThat(ownedSpaces.countOf(OLIVIA)).isEqualTo(owned).isOne();
    }

    @Test
    void aLeftoverIdentityMembershipGivesNoAccess() throws SQLException {

        // given
        var id = hubWithAlice(HubVisibility.PRIVATE);
        signInTo(id, OLIVIA);
        when(identityOrganizations.memberSubjects(id)).thenReturn(List.of(OLIVIA, ALICE, BOB));

        // when
        convert(id);

        // then
        assertThat(departures(id, BOB, "LEFT")).isOne();
        assertThat(rows("organization_departure", "subject", id, ALICE)).isZero();
        assertThat(rows("organization_departure", "subject", id, OLIVIA)).isZero();
        assertThat(noticesOf(id, BOB)).isZero();
        verify(identityOrganizations).removeMember(id, BOB);
        mvc.get().uri("/axonia/communities").with(signedIn(id, BOB)).assertThat().hasStatus(403);
    }

    @Test
    void somebodyErasedWhomTheIdentityProviderStillListedLeavesNoTrace() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        when(identityOrganizations.memberSubjects(id)).thenReturn(List.of(OLIVIA, "departure-erased"));
        when(identityOrganizations.isAccountGone("departure-erased")).thenReturn(true);

        // when
        convert(id);

        // then
        verify(identityOrganizations).removeMember(id, "departure-erased");
        assertThat(rows("organization_departure", "subject", id, "departure-erased")).isZero();
        assertThat(rows("identity_user", "user_id", id, "departure-erased")).isZero();
    }

    @Test
    void renamingTheCommunityAfterwardsKeepsTheCompanyName() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        convert(id);
        clearInvocations(identityOrganizations);

        // when
        communityService.update(id, new UpdateCommunityRequest("Backend Guild", kindIn(id), "New"));

        // then
        assertThat(communityName(id)).isEqualTo("Backend Guild");
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        verifyNoInteractions(identityOrganizations);
    }

    private void leave(String id, String subject) {

        signInTo(id, subject);
        membershipService.leave(id);
    }

    private void assertAnswersAlike(String uri, String former, String unknown) {

        var formerAnswer = mvc.get().uri(uri, former).with(anonymous()).exchange();
        var unknownAnswer = mvc.get().uri(uri, unknown).with(anonymous()).exchange();
        assertThat(formerAnswer).hasStatus(404);
        assertThat(unknownAnswer).hasStatus(404);
        assertThat(textOf(formerAnswer).replace(former, "")).isEqualTo(textOf(unknownAnswer).replace(unknown, ""));
    }

    private static String textOf(MvcTestResult answer) {

        try {
            return answer.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static RequestPostProcessor signedIn(String id, String subject) {

        return jwt().jwt(token -> token.subject(subject).claim("org", id));
    }

    private List<String> permissionsOfTheOwner(String id) {

        return OrganizationScope
                .runAs(id,
                        () -> jdbc.queryForList("SELECT p.permission FROM role_permission p "
                                + "JOIN role r ON r.id = p.role_id WHERE r.organization_id = :id AND r.slug = 'owner'",
                                Map.of("id", id), String.class));
    }

    private List<String> roleTexts(String id) {

        return OrganizationScope.runAs(id,
                () -> jdbc.queryForList("SELECT description FROM role WHERE organization_id = :id ORDER BY slug",
                        Map.of("id", id), String.class));
    }

    private static void aSessionAndAnArtifactIn(String id) throws SQLException {

        asOwner(("INSERT INTO community_session (organization_id, community_id, status, scheduled_at, "
                + "facilitator_user_id, notes, recording_url, has_time, created_at, updated_at, version) "
                + "SELECT organization_id, id, 'SCHEDULED', now(), '%s', '', '', true, now(), now(), 0 "
                + "FROM communities WHERE organization_id = '%s'").formatted(OLIVIA, id));
        asOwner(("INSERT INTO artifact (organization_id, community_id, type_id, title, description, url, "
                + "contributor_user_id, status, search_document, created_at, updated_at, version) "
                + "SELECT c.organization_id, c.id, (SELECT min(t.id) FROM artifact_type t "
                + "WHERE t.organization_id = c.organization_id), 'Runbook', '', 'https://example.test/runbook', '%s', "
                + "'PUBLISHED', 'runbook', now(), now(), 0 FROM communities c WHERE c.organization_id = '%s'")
                .formatted(OLIVIA, id));
    }
}

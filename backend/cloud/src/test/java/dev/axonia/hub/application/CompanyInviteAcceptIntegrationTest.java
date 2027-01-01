package dev.axonia.hub.application;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClientException;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CompanyInviteAcceptIntegrationTest extends CompanyTestSupport {

    @Autowired
    private LiveInvites liveInvites;

    @Autowired
    private CompanyJoining joining;

    private static final String GUILD = "platform-guild";

    @Autowired
    private MemberRemovals removals;

    @Test
    void aLinkJoinsTheCompany() throws SQLException {

        // given
        var company = openedCompany();
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);

        // when
        var accepted = acceptance.accept(code, null);

        // then
        assertThat(accepted).isEqualTo(
                AcceptedInvite.builder().id(company).name("Northwind").kind(OrganizationKind.ENTERPRISE).build());
        verify(identityOrganizations).ensureHubOrganization(company, "Northwind");
        verify(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(isMemberOf(company, GUILD, ALICE)).isZero();
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(uses(code)).isOne();
    }

    @Test
    void theSameLinkLetsSeveralPeopleIn() throws SQLException {

        // given
        openedCompany();
        var code = invites.linkOrNew().code();

        // when
        signInTo(null, ALICE);
        acceptance.accept(code, null);
        signInTo(null, BOB);
        acceptance.accept(code, null);

        // then
        assertThat(uses(code)).isEqualTo(2);
    }

    @Test
    void aLinkNamingACommunityJoinsItToo() throws SQLException {

        // given
        var company = openedCompany();
        community(company, "data-guild", "Data Guild", "ACTIVE");
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);
        assertThat(inviteService.preview(code, "data-guild").communityName()).isEqualTo("Data Guild");

        // when
        var accepted = acceptance.accept(code, "data-guild");

        // then
        assertThat(accepted.communitySlug()).isEqualTo("data-guild");
        assertThat(isMemberOf(company, "data-guild", ALICE)).isOne();
        assertThat(isMemberOf(company, GUILD, ALICE)).isZero();
    }

    @Test
    void aMemberFollowingACommunityLinkJoinsThatCommunity() throws SQLException {

        // given
        var company = openedCompany();
        community(company, "data-guild", "Data Guild", "ACTIVE");
        var code = invites.linkOrNew().code();
        profile(company, ALICE);
        signInTo(company, ALICE);

        // when
        var accepted = acceptance.accept(code, "data-guild");

        // then
        assertThat(accepted.communitySlug()).isEqualTo("data-guild");
        assertThat(isMemberOf(company, "data-guild", ALICE)).isOne();
        assertAlreadyMember(code, "data-guild");
        assertAlreadyMember(code, null);
        assertThat(uses(code)).isZero();
    }

    @Test
    void anArchivedCommunityIsIgnored() throws SQLException {

        // given
        var company = openedCompany();
        community(company, "old-guild", "Old Guild", "ARCHIVED");
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);

        // when
        var preview = inviteService.preview(code, "old-guild");
        var accepted = acceptance.accept(code, "old-guild");

        // then
        assertThat(preview).isEqualTo(inviteService.preview(code, "never-existed"));
        assertThat(preview.communityName()).isNull();
        assertThat(accepted.communitySlug()).isNull();
        assertThat(isMemberOf(company, "old-guild", ALICE)).isZero();
    }

    @Test
    void aCommunityOfAnotherCompanyIsNotNamed() throws SQLException {

        // given
        var other = openedCompany();
        community(other, "secret-guild", "Secret Guild", "ACTIVE");
        openedCompany();
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);

        // when
        var preview = inviteService.preview(code, "secret-guild");
        var accepted = acceptance.accept(code, "secret-guild");

        // then
        assertThat(preview.communityName()).isNull();
        assertThat(accepted.communitySlug()).isNull();
        assertThat(isMemberOf(other, "secret-guild", ALICE)).isZero();
    }

    @Test
    void anAccountOfCompanyAJoinsCompanyBAndLeavesIt() throws SQLException {

        // given
        var companyA = company();
        profile(companyA, ALICE);
        var companyB = openedCompany();
        var code = invites.linkOrNew().code();

        // when
        signInTo(companyA, ALICE);
        acceptance.accept(code, GUILD);
        profile(companyB, ALICE);

        // then
        assertThat(isMemberOf(companyB, GUILD, ALICE)).isOne();

        // when
        signInTo(companyB, ALICE);
        removals.leave();

        // then
        assertThat(departures(companyB, ALICE, "LEFT")).isOne();
        assertThat(isMemberOf(companyB, GUILD, ALICE)).isZero();
        assertThat(active(companyA, ALICE)).isTrue();
        assertThat(departures(companyA, ALICE, "LEFT")).isZero();

        // when
        signInTo(companyA, ALICE);
        acceptance.accept(code, null);

        // then
        assertThat(departures(companyB, ALICE, "LEFT")).isZero();
        assertThat(active(companyB, ALICE)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aLinkThatDiesBetweenLookingItUpAndJoiningOpensNothing(boolean reset) throws SQLException {

        // given
        var company = openedCompany();
        var invite = liveInvites.require(invites.linkOrNew().code()).invite();
        if (reset) {
            invites.reset();
        } else {
            invites.switchLinks(false);
        }

        // when / then
        assertThatThrownBy(() -> OrganizationScope.runAs(company, () -> joining.join(invite, ALICE, "platform-guild")))
                .isInstanceOf(NotFoundException.class).hasMessage("Invite not found");
        assertThat(isMemberOf(company, "platform-guild", ALICE)).isZero();
    }

    @Test
    void aMembersLinkResetBetweenLookingItUpAndJoiningOpensNothing() throws SQLException {

        // given
        var company = openedCompany();
        community(company, "data-guild", "Data Guild", "ACTIVE");
        profile(company, ALICE);
        var invite = liveInvites.require(invites.linkOrNew().code()).invite();
        invites.reset();

        // when / then
        assertThatThrownBy(() -> OrganizationScope.runAs(company, () -> joining.join(invite, ALICE, "data-guild")))
                .isInstanceOf(NotFoundException.class).hasMessage("Invite not found");
        assertThat(isMemberOf(company, "data-guild", ALICE)).isZero();
    }

    @Test
    void aRemovedPersonIsRefused() throws SQLException {

        // given
        var company = openedCompany();
        var code = invites.linkOrNew().code();
        profile(company, ALICE);
        removals.remove(ALICE, false);
        clearInvocations(identityOrganizations);
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> acceptance.accept(code, GUILD)).isInstanceOf(ForbiddenException.class)
                .extracting("code").isEqualTo("removed_from_organization");
        assertThat(isMemberOf(company, GUILD, ALICE)).isZero();
        assertThat(uses(code)).isZero();
        verify(identityOrganizations, never()).addMember(any(), any());
    }

    @ParameterizedTest
    @EnumSource(OrganizationKind.class)
    void somebodyADirectorySwitchedOffIsRefusedHereAndAtTheIdentityProvider(OrganizationKind kind) throws SQLException {

        // given
        String organization;
        String code;
        if (kind == OrganizationKind.HUB) {
            organization = hub(HubVisibility.PRIVATE);
            signInTo(organization, OLIVIA);
            code = inviteService.create(organization, new CreateInviteRequest(null, null)).code();
        } else {
            organization = openedCompany();
            code = invites.linkOrNew().code();
        }
        asOwner(("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) "
                + "VALUES ('%s', '%s', 'DIRECTORY', now())").formatted(organization, ALICE));
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("managed_by_directory");
        assertThat(departures(organization, ALICE, "DIRECTORY")).isOne();
        verify(identityOrganizations, never()).addMember(any(), eq(ALICE));
    }

    @Test
    void removingSomebodyWithTheLinkResetEndsIt() throws SQLException {

        // given
        var company = openedCompany();
        var code = invites.linkOrNew().code();
        profile(company, ALICE);
        assertThat(removals.standingOf(ALICE).resettableInvites()).isTrue();

        // when
        removals.remove(ALICE, true);

        // then
        signInTo(null, BOB);
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void anIdentityProviderThatDidNotAnswerIsAskedAgain() throws SQLException {

        // given
        openedCompany();
        var code = invites.linkOrNew().code();
        signInTo(null, ALICE);
        doThrow(new RestClientException("no answer")).when(identityOrganizations).addMember(any(), eq(ALICE));
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(RestClientException.class);

        // when
        doNothing().when(identityOrganizations).addMember(any(), eq(ALICE));
        clearInvocations(identityOrganizations);
        acceptance.accept(code, null);

        // then
        verify(identityOrganizations).addMember("kc-org", ALICE);
    }

    @Test
    void aCommunitysLinkAnswersItsCardAndItsKind() throws SQLException {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);
        var code = inviteService.create(hub, new CreateInviteRequest(null, null)).code();
        signInTo(null, ALICE);

        // when
        var preview = inviteService.preview(code, "anything");
        var accepted = acceptance.accept(code, "anything");

        // then
        assertThat(preview.kind()).isEqualTo(OrganizationKind.HUB);
        assertThat(preview.memberCount()).isOne();
        assertThat(preview.communityName()).isNull();
        assertThat(accepted.kind()).isEqualTo(OrganizationKind.HUB);
        assertThat(accepted.visibility()).isEqualTo(HubVisibility.PRIVATE);
        assertThat(accepted.memberCount()).isEqualTo(2);
        assertThat(accepted.communitySlug()).isNull();
        assertAlreadyMember(code, null);
    }

    private void assertAlreadyMember(String code, String community) {
        assertThatThrownBy(() -> acceptance.accept(code, community)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("ALREADY_MEMBER");
    }

    private static long uses(String code) throws SQLException {
        return countAsOwner("SELECT use_count FROM community_invite WHERE code = '" + code + "'");
    }
}

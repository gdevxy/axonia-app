package dev.axonia.hub.application;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.within;

class CompanyInvitesTest extends CompanyTestSupport {

    private static final String UNKNOWN_CODE = "neverExists";

    @Test
    void oneLinkLivesPerCompany() throws SQLException {

        // given
        var company = openedCompany();
        assertThat(invites.link()).isEmpty();

        // when
        var made = invites.linkOrNew();

        // then
        assertThat(invites.linkOrNew()).isEqualTo(made);
        assertThat(invites.link()).contains(made);
        assertThat(liveLinks(company)).isOne();
    }

    @Test
    void twoCopiedAtOnceAreTheSameLink() throws Exception {

        // given
        var company = openedCompany();

        // when
        var links = atOnce(() -> linkedBy(company), () -> linkedBy(company));

        // then
        assertThat(links.get(0)).isEqualTo(links.get(1));
        assertThat(liveLinks(company)).isOne();
    }

    @Test
    void itExpiresAfterSevenDays() throws SQLException {

        // given
        var company = openedCompany();

        // when
        var link = invites.linkOrNew();

        // then
        assertThat(link.expiresAt()).isCloseTo(Instant.now().plus(Duration.ofDays(7)), within(Duration.ofMinutes(5)));
        expire(company);
        assertThat(invites.link()).isEmpty();
        assertDead(link.code());
        assertThat(invites.linkOrNew().code()).isNotEqualTo(link.code());
    }

    @Test
    void resetKillsTheOldLinkFirst() throws SQLException {

        // given
        var company = openedCompany();
        var old = invites.linkOrNew();

        // when
        var fresh = invites.reset();

        // then
        assertThat(fresh.code()).isNotEqualTo(old.code());
        assertThat(invites.link()).contains(fresh);
        assertThat(liveLinks(company)).isOne();
        assertDead(old.code());
        assertThat(inviteService.preview(fresh.code(), null).name()).isEqualTo("Northwind");
    }

    @Test
    void twoResetsAtOnceLeaveOneLink() throws Exception {

        // given
        var company = openedCompany();
        invites.linkOrNew();

        // when
        var links = atOnce(() -> resetBy(company), () -> resetBy(company));

        // then
        assertThat(liveLinks(company)).isOne();
        signInTo(company, OLIVIA);
        assertThat(links).contains(invites.link().orElseThrow());
    }

    @Test
    void aProvisionedCompanyHasNoLinkUntilItsOwnerSwitchesItOn() throws SQLException {

        // given
        var company = company();
        signInTo(company, OLIVIA);
        assertThat(companies.current()).isEqualTo(new CompanyState(false, false, false, false));
        assertLinksAreOff();

        // when
        invites.switchLinks(true);

        // then
        assertThat(companies.current()).isEqualTo(new CompanyState(false, true, false, false));
        assertThat(inviteService.preview(invites.linkOrNew().code(), null).name()).isEqualTo("Northwind");
    }

    @Test
    void switchingOffKillsTheLink() throws SQLException {

        // given
        openedCompany();
        var link = invites.linkOrNew();

        // when
        invites.switchLinks(false);

        // then
        assertThat(companies.current()).isEqualTo(new CompanyState(true, false, false, false));
        assertLinksAreOff();
        assertDead(link.code());
        invites.switchLinks(true);
        assertThat(invites.link()).isEmpty();
        assertDead(link.code());
    }

    @Test
    void onlyAnOwnerSwitchesTheLinks() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        mayInvite(company, ALICE);
        signInTo(company, ALICE);

        // when / then
        assertThatThrownBy(() -> invites.switchLinks(false)).isInstanceOf(ForbiddenException.class);
        assertThat(companies.current().inviteLinks()).isTrue();
    }

    @Test
    void aRoleGrantedInviteMayCopyIt() throws SQLException {

        // given
        var company = openedCompany();
        var link = invites.linkOrNew();
        profile(company, ALICE);
        mayInvite(company, ALICE);

        // when
        signInTo(company, ALICE);

        // then
        assertThat(invites.link()).contains(link);
        assertThat(invites.linkOrNew()).isEqualTo(link);
        assertThat(invites.reset().code()).isNotEqualTo(link.code());
    }

    @Test
    void anOrganizerWithoutItMayNot() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        asOwner("INSERT INTO memberships (organization_id, community_id, user_id, role, joined_at, updated_at, "
                + "version) SELECT organization_id, id, '" + ALICE + "', 'ORGANIZER', now(), now(), 0 "
                + "FROM communities WHERE organization_id = '" + company + "'");
        signInTo(company, ALICE);

        // when / then
        for (var call : List.<ThrowingCallable>of(invites::link, invites::linkOrNew, invites::reset)) {
            assertThatThrownBy(call).isInstanceOf(ForbiddenException.class);
        }
        assertThat(liveLinks(company)).isZero();
    }

    @Test
    void aDeadLinkLooksLikeOneThatNeverExisted() throws SQLException {

        // given
        var reset = openedCompany();
        var resetCode = invites.linkOrNew().code();
        invites.reset();
        var expired = openedCompany();
        var expiredCode = invites.linkOrNew().code();
        expire(expired);
        openedCompany();
        var switchedOffCode = invites.linkOrNew().code();
        invites.switchLinks(false);
        var suspended = openedCompany();
        var suspendedCode = invites.linkOrNew().code();
        asOwner("UPDATE organization SET lifecycle_state = 'SUSPENDED' WHERE id = '" + suspended + "'");

        // when / then
        assertThat(reset).isNotEqualTo(expired);
        assertDead(resetCode);
        assertDead(expiredCode);
        assertDead(switchedOffCode);
        assertDead(suspendedCode);
    }

    /** The switch is asked beside the link, so no link outlives it whoever wrote the row. */
    @Test
    void aLinkLeftBehindByTheSwitchOpensNothing() throws SQLException {

        // given
        var company = openedCompany();
        var link = invites.linkOrNew();

        // when
        asOwner("UPDATE company_space SET invite_links = false WHERE organization_id = '" + company + "'");

        // then
        assertDead(link.code());
    }

    @Test
    void aSuspendedCommunitysLinkLooksTheSame() throws SQLException {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);
        var code = inviteService.create(hub, new CreateInviteRequest(null, null)).code();

        // when
        asOwner("UPDATE organization SET lifecycle_state = 'SUSPENDED' WHERE id = '" + hub + "'");

        // then
        assertDead(code);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "ENABLED", "DISABLED"})
    void connectingALoginLeavesTheSwitch(String status) throws SQLException {

        // given
        var company = openedCompany();
        var link = invites.linkOrNew();

        // when
        connection(company, status);

        // then
        assertThat(companies.current()).isEqualTo(new CompanyState(true, true, true, true));
        assertThat(invites.link()).contains(link);
        assertThat(inviteService.preview(link.code(), null).id()).isEqualTo(company);
    }

    @Test
    void theInviterIsNamed() throws SQLException {

        // given
        var company = openedCompany();

        // when
        var preview = inviteService.preview(invites.linkOrNew().code(), null);

        // then
        assertThat(preview.id()).isEqualTo(company);
        assertThat(preview.inviterName()).isEqualTo(OLIVIA);
    }

    @Test
    void aDepartedInviterIsNotNamed() throws SQLException {

        // given
        var company = openedCompany();
        var code = invites.linkOrNew().code();

        // when
        asOwner("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) VALUES ('" + company
                + "', '" + OLIVIA + "', 'LEFT', now())");

        // then
        assertThat(inviteService.preview(code, null).inviterName()).isNull();
    }

    @Test
    void aCommunityHasNoCompanySettings() throws SQLException {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);

        // when / then
        for (var call : List.<ThrowingCallable>of(companies::current, invites::link, invites::linkOrNew, invites::reset,
                () -> invites.switchLinks(true))) {
            assertThatThrownBy(call).isInstanceOf(NotFoundException.class);
        }
        assertThat(countAsOwner("SELECT count(*) FROM company_space WHERE organization_id = '" + hub + "'")).isZero();
    }

    private InviteLink linkedBy(String company) {
        signInTo(company, OLIVIA);
        return invites.linkOrNew();
    }

    private InviteLink resetBy(String company) {
        signInTo(company, OLIVIA);
        return invites.reset();
    }

    private void assertLinksAreOff() {
        for (var call : List.<ThrowingCallable>of(invites::link, invites::linkOrNew, invites::reset)) {
            assertThatThrownBy(call).isInstanceOf(ConflictException.class).extracting("code")
                    .isEqualTo("invite_links_off");
        }
    }

    private void assertDead(String code) {

        assertThat(catchThrowable(() -> inviteService.preview(code, null))).isInstanceOf(NotFoundException.class)
                .hasMessage(catchThrowable(() -> inviteService.preview(UNKNOWN_CODE, null)).getMessage());
        assertThat(catchThrowable(() -> acceptance.accept(code, "platform-guild")))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(catchThrowable(() -> acceptance.accept(UNKNOWN_CODE, null)).getMessage());
    }

    private static void expire(String organizationId) throws SQLException {
        asOwner("UPDATE community_invite SET expires_at = now() - interval '1 second' WHERE organization_id = '"
                + organizationId + "'");
    }

    private static void mayInvite(String organizationId, String subject) throws SQLException {

        asOwner("INSERT INTO role (organization_id, name, description, system, slug, created_at, updated_at, version) "
                + "VALUES ('" + organizationId + "', 'Inviter', '', false, 'inviter', now(), now(), 0)");
        asOwner("INSERT INTO role_permission (role_id, permission) SELECT id, 'invite:write' FROM role "
                + "WHERE slug = 'inviter' AND organization_id = '" + organizationId + "'");
        asOwner("INSERT INTO role_binding (organization_id, subject_type, subject_id, role_id, created_at, updated_at, "
                + "version) SELECT organization_id, 'USER', '" + subject + "', id, now(), now(), 0 FROM role "
                + "WHERE slug = 'inviter' AND organization_id = '" + organizationId + "'");
    }
}

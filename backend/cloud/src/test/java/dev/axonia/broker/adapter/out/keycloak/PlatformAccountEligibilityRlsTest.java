package dev.axonia.broker.adapter.out.keycloak;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClientException;

import dev.axonia.PersonRowsRoleConnectedTestSupport;
import dev.axonia.broker.adapter.out.persistence.EnterpriseOnlyMemberships;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.broker.application.RealmAccountImport;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.broker.domain.RealmAccount;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.shared.api.security.CurrentToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * Who gets a platform account, driven the way a browser drives it: through the real request stack as
 * {@code axonia_app}, with only Keycloak's reads stood in for.
 *
 * <p>
 * Every enterprise member's fresh sign-in names no Organization, and the lobby's first call is
 * {@code GET /me/organizations}. The token cannot say whether that person is an enterprise's workforce, and nobody here
 * has a way in of their own unless a test says so. These tests follow the whole sequence to where it shows: whether an
 * account is written, and whether the operator's Members window lists the person.
 *
 * <p>
 * The Keycloak backfill is the other writer, so it is followed the same way: the real import over the real views and
 * account writer, with only the realm listing stood in for.
 *
 * <p>
 * Declares the same overrides as {@code PersonPrivacyRlsTest}, so both share one cached context. The provisioning
 * filter in it is one instance with one debounce window, so every test here signs in a subject of its own.
 */
@AutoConfigureMockMvc
class PlatformAccountEligibilityRlsTest extends PersonRowsRoleConnectedTestSupport {

    private static final String ENTERPRISE = "eligibility-enterprise";

    private static final String HUB = "eligibility-hub";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private PlatformAccounts platformAccounts;

    @Autowired
    private EnterpriseOnlyMemberships enterpriseOnlyMemberships;

    @Autowired
    private Clock clock;

    @MockitoBean
    private OrganizationMembershipSource memberships;

    @MockitoBean
    private IdentityOrganizations identityOrganizations;

    @MockitoBean
    private IdentityAccounts identityAccounts;

    @MockitoBean
    private MemberIdentityLinks identityLinks;

    @MockitoBean
    private PasswordCredentials passwords;

    @BeforeEach
    void registerAnEnterpriseAndAHub() throws SQLException {

        CurrentToken.setAllowDefaultFallback(false);
        asOwner("INSERT INTO organization (id, name, kind, lifecycle_state, created_at, " + "updated_at) VALUES ('"
                + ENTERPRISE + "', 'Acme', 'ENTERPRISE', 'ACTIVE', now(), " + "now()), ('" + HUB
                + "', 'Hub', 'HUB', 'ACTIVE', now(), now())");
    }

    @AfterEach
    void removeWhatThisClassWrote() throws SQLException {

        CurrentToken.setAllowDefaultFallback(true);
        SecurityContextHolder.clearContext();
        asOwner("DELETE FROM platform_account WHERE subject LIKE 'eligibility-%'");
        asOwner("DELETE FROM identity_user WHERE organization_id IN ('" + ENTERPRISE + "', '" + HUB + "')");
        asOwner("DELETE FROM organization WHERE id IN ('" + ENTERPRISE + "', '" + HUB + "')");
    }

    @Test
    void anEnterpriseMembersOrganizationlessArrivalRecordsNoAccount() throws SQLException {

        // given
        var subject = "eligibility-employee";
        givenMemberships(subject, ENTERPRISE);

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void anOrganizationlessArrivalOfSomebodyAlsoInAHubRecordsTheAccount() throws SQLException {

        // given
        var subject = "eligibility-hub-member";
        givenMemberships(subject, ENTERPRISE, HUB);

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isOne();
    }

    @Test
    void anOrganizationlessArrivalOfSomebodyWhoJoinedNothingRecordsTheAccount() throws SQLException {

        // given
        var subject = "eligibility-nomad";
        givenMemberships(subject);
        when(identityLinks.federatedIdentitiesOf(subject)).thenReturn(List.of("google"));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isOne();
    }

    /** A company that switched somebody off is no longer listed, and its login is still their only way in. */
    @Test
    void anOrganizationlessArrivalThroughACompanyLoginAloneRecordsNoAccount() throws SQLException {

        // given
        var subject = "eligibility-switched-off";
        givenMemberships(subject);
        when(identityLinks.federatedIdentitiesOf(subject)).thenReturn(List.of("eligibility-sso"));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void aFailedMembershipReadRecordsNothingAndTheRequestStillSucceeds() throws SQLException {

        // given
        var subject = "eligibility-unknowable";
        when(memberships.membershipsFor(subject)).thenThrow(new RestClientException("Keycloak down"));

        // when
        var actual = mvc.get().uri("/axonia/access/me").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isZero();
    }

    /**
     * SCIM deprovisioning keeps the member's row, inactive, and Keycloak still lists them in the enterprise, so they
     * remain its workforce.
     */
    @Test
    void aDeprovisionedEmployeesArrivalRecordsNoAccount() throws SQLException {

        // given
        var subject = "eligibility-deprovisioned";
        membership(ENTERPRISE, subject, false);
        givenMemberships(subject, ENTERPRISE);

        // when
        mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();

        // then
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void aSignInIntoAnEnterpriseErasesAStrayAccountOfItsWorkforce() throws SQLException {

        // given
        var subject = "eligibility-stray";
        account(subject);
        givenMemberships(subject, ENTERPRISE);

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInto(ENTERPRISE, subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void somebodyWithTheirOwnWayInKeepsTheirAccountWhenACompanyIsTheirOnlyMembership() throws SQLException {

        // given
        var subject = "eligibility-owner";
        givenMemberships(subject, ENTERPRISE);
        when(identityLinks.federatedIdentitiesOf(subject)).thenReturn(List.of("google"));

        // when
        mvc.get().uri("/axonia/me/organizations").with(signedInWithNoOrganization(subject)).exchange();
        var recorded = accounts(subject);
        mvc.get().uri("/axonia/me/organizations").with(signedInto(ENTERPRISE, subject)).exchange();

        // then
        assertThat(recorded).isOne();
        assertThat(accounts(subject)).isOne();
    }

    @Test
    void anAccountIsKeptWhenItsWaysInCannotBeRead() throws SQLException {

        // given
        var subject = "eligibility-unreadable";
        account(subject);
        givenMemberships(subject, ENTERPRISE);
        when(identityLinks.federatedIdentitiesOf(subject)).thenThrow(new RestClientException("Keycloak down"));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(signedInto(ENTERPRISE, subject)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        assertThat(accounts(subject)).isOne();
    }

    @Test
    void aSignInIntoAnEnterpriseKeepsTheAccountOfSomebodyActiveInAHub() throws SQLException {

        // given
        var subject = "eligibility-stray-hubber";
        account(subject);
        membership(HUB, subject, true);
        givenMemberships(subject, ENTERPRISE, HUB);

        // when
        mvc.get().uri("/axonia/me/organizations").with(signedInto(ENTERPRISE, subject)).exchange();

        // then
        assertThat(accounts(subject)).isOne();
    }

    /**
     * A SCIM delete only deactivates the enterprise row: the Keycloak user stays enabled and in the Organization, so
     * the realm lists the ex-employee like anybody else.
     */
    @Test
    void theBackfillRecordsNoAccountForADeprovisionedEmployee() throws SQLException {

        // given
        var subject = "eligibility-backfill-leaver";
        membership(ENTERPRISE, subject, false);

        // when
        backfill(subject);

        // then
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void theBackfillRecordsNoAccountForAnActiveEmployee() throws SQLException {

        // given
        var subject = "eligibility-backfill-employee";
        membership(ENTERPRISE, subject, true);

        // when
        backfill(subject);

        // then
        assertThat(accounts(subject)).isZero();
    }

    @Test
    void theBackfillRecordsAFormerEmployeeWhoIsActiveInAHub() throws SQLException {

        // given
        var subject = "eligibility-backfill-hubber";
        membership(ENTERPRISE, subject, false);
        membership(HUB, subject, true);

        // when
        backfill(subject);

        // then
        assertThat(accounts(subject)).isOne();
    }

    @Test
    void theBackfillRecordsSomebodyWhoJoinedNothing() throws SQLException {

        // given
        var subject = "eligibility-backfill-nomad";

        // when
        backfill(subject);

        // then
        assertThat(accounts(subject)).isOne();
    }

    /** The real import over the real views and writer, with only the Keycloak listing stood in for. */
    private void backfill(String subject) {

        var realm = mock(KeycloakRealmAccounts.class);
        when(realm.all()).thenReturn(List.of(new RealmAccount(subject, subject, subject + "@example.test", "Person",
                Instant.parse("2025-03-14T10:15:00Z"), true, false)));
        new RealmAccountImport(realm, enterpriseOnlyMemberships, platformAccounts, clock).importRealm();
    }

    private void givenMemberships(String subject, String... organizationIds) {

        when(memberships.membershipsFor(subject))
                .thenReturn(List.of(organizationIds).stream().map(id -> new OrganizationMembership(id, id)).toList());
    }

    private static RequestPostProcessor signedInWithNoOrganization(String subject) {

        return jwt()
                .jwt(token -> token.subject(subject).claim("email", subject + "@example.test").claim("name", "Person"));
    }

    private static RequestPostProcessor signedInto(String organizationId, String subject) {

        return jwt().jwt(token -> token.subject(subject).claim("org", organizationId)
                .claim("email", subject + "@example.test").claim("name", "Person"));
    }

    private static void membership(String organizationId, String subject, boolean active) throws SQLException {

        asOwner("INSERT INTO identity_user (organization_id, user_id, display_name, active, scim_id, arrival, "
                + "created_at, updated_at, version) VALUES ('" + organizationId + "', '" + subject + "', 'Person', "
                + active + ", 'scim-" + subject + "', 'SYNCED', now(), now(), 0)");
    }

    private static void account(String subject) throws SQLException {

        asOwner("INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) VALUES ('"
                + subject + "', '" + subject + "@example.test', 'Person', now(), now())");
    }

    private static long accounts(String subject) throws SQLException {

        return countAsOwner("SELECT count(*) FROM platform_account WHERE subject = '" + subject + "'");
    }
}

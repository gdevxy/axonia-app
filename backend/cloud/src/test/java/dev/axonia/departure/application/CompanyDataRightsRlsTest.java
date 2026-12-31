package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.privacy.application.ErasureBlocker;
import dev.axonia.privacy.application.ErasureBlocker.BlockerKind;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * Exporting and erasing inside a company, connected as {@code axonia_app}: a company's connections are under row
 * security, so vouching read in the wrong scope would find none and let a company's rows go.
 */
class CompanyDataRightsRlsTest extends DepartureTestSupport {

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private AccountOwnership ownership;

    @Autowired
    private MockMvcTester mvc;

    @BeforeEach
    void aliceSignsInWithGoogle() {

        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google"));
    }

    @Test
    void everyAliasOfACompanysConnectionsVouchesAndNoOtherCompanys() throws SQLException {

        // given
        var company = company();
        var other = company();
        connect(company, "base");
        connect(other, "other");

        // when / then
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(company, "base")));
        assertThat(ownership.vouchedBy(company, ALICE)).isTrue();
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(company, "base") + "--second"));
        assertThat(ownership.vouchedBy(company, ALICE)).isTrue();
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(other, "other")));
        assertThat(ownership.vouchedBy(company, ALICE)).isFalse();
    }

    /** The caller's own scope, here another company's, never decides what is read. */
    @Test
    void vouchingIsReadInTheCompanysScopeWhoeverAsks() throws SQLException {

        // given
        var company = company();
        connect(company, "scoped");
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(company, "scoped")));
        signInTo(company(), ALICE);

        // when / then
        assertThat(ownership.vouchedBy(company, ALICE)).isTrue();
    }

    @Test
    void somebodyADirectoryManagesIsVouchedFor() throws SQLException {

        // given
        var company = companyWithAlice();
        asOwner("UPDATE identity_user SET external_id = 'directory-alice' WHERE organization_id = '%s' "
                .formatted(company) + "AND user_id = '%s'".formatted(ALICE));

        // when / then
        assertThat(ownership.vouchedBy(company, ALICE)).isTrue();
        assertBlockedBy(company);
    }

    @Test
    void somebodyWhoJoinedACompanyByLinkErases() throws SQLException {

        // given
        var company = companyWithAlice();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", company, ALICE)).isZero();
        assertThat(communities(company, ALICE)).isZero();
        assertThat(bindings(company, ALICE)).isZero();
        assertThat(rows("identity_user", "user_id", company, OLIVIA)).isOne();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void aVouchingCompanyRefusesAndIsNamed() throws SQLException {

        // given
        var company = companyWithAlice();
        connect(company, "vouching");
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google", alias(company, "vouching")));

        // when / then
        assertBlockedBy(company);
    }

    @Test
    void aCompanyLoginOnlyAccountCannotErase() throws SQLException {

        // given
        var company = companyWithAlice();
        connect(company, "only");
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(company, "only")));

        // when / then
        assertBlockedBy(company);
    }

    @Test
    void rowsOfACompanyThatVouchedStayWithIt() throws SQLException {

        // given
        var vouched = companyWithAlice();
        connect(vouched, "past");
        var joinedByLink = company();
        member(joinedByLink, ALICE);
        departed(vouched);
        departed(joinedByLink);
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google", alias(vouched, "past")));

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", vouched, ALICE)).isOne();
        assertThat(rows("identity_user", "user_id", joinedByLink, ALICE)).isZero();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void theSoleOwnerOfACompanyIsRefused() throws SQLException {

        // given
        var company = company();
        when(membershipSource.membershipsFor(OLIVIA))
                .thenReturn(List.of(new OrganizationMembership(company, "Northwind")));
        when(passwords.hasPassword(OLIVIA)).thenReturn(true);

        // when / then
        assertThat(accountErasure.preflight(OLIVIA).blockers()).singleElement().satisfies(blocker -> {
            assertThat(blocker.kind()).isEqualTo(BlockerKind.SOLE_OWNER);
            assertThat(blocker.organizationName()).isEqualTo("Northwind");
            assertThat(blocker.communityName()).isNull();
        });
        assertThatThrownBy(() -> accountErasure.erase(OLIVIA)).isInstanceOf(ConflictException.class);
        verify(identityAccounts, never()).deleteAccount(any());
    }

    /** Whoever the directory puts in the group owns too, but only while it says so. */
    @Test
    void theLastPersonOwningBesideADirectoryGroupIsRefused() throws SQLException {

        // given
        var company = company();
        asOwner("INSERT INTO role_binding (organization_id, subject_type, subject_id, role_id, created_at, "
                + "updated_at, version) SELECT organization_id, 'GROUP', 'admins', id, now(), now(), 0 FROM role "
                + "WHERE organization_id = '%s' AND name = 'Owner'".formatted(company));
        when(membershipSource.membershipsFor(OLIVIA))
                .thenReturn(List.of(new OrganizationMembership(company, "Northwind")));
        when(passwords.hasPassword(OLIVIA)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> accountErasure.erase(OLIVIA)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("SOLE_OWNER");
        assertThat(ownersOf(company, OLIVIA)).containsExactly(OLIVIA);
    }

    @Test
    void somebodyTheDirectorySwitchedOffIsNotBlockedAndTheCompanyKeepsItsRows() throws SQLException {

        // given
        var company = companyWithAlice();
        asOwner("UPDATE identity_user SET external_id = 'directory-alice', active = false WHERE organization_id = '%s' "
                .formatted(company) + "AND user_id = '%s'".formatted(ALICE));

        // when
        assertThat(accountErasure.preflight(ALICE).permitted()).isTrue();
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", company, ALICE)).isOne();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void aCompanyLoginOnlyAccountLeavesNothingInACompanyItJoinedByLinkAndLeft() throws SQLException {

        // given
        var employer = companyWithAlice();
        connect(employer, "employer");
        var joinedByLink = company();
        member(joinedByLink, ALICE);
        departed(employer);
        departed(joinedByLink);
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(alias(employer, "employer")));

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", joinedByLink, ALICE)).isZero();
        assertThat(rows("identity_user", "user_id", employer, ALICE)).isOne();
    }

    @Test
    void dataRightsReadEachWayInOnce() throws SQLException {

        // given
        var company = companyWithAlice();
        connect(company, "once");
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of());
        when(passwords.hasPassword(ALICE)).thenReturn(true);
        get("data-rights", company);
        clearInvocations(identityLinks, passwords);

        // when
        var actual = get("data-rights", company);

        // then
        assertThat(actual).hasStatusOk().bodyJson().isEqualTo("{\"ownsAccount\":true,\"canExport\":true}");
        verify(identityLinks).federatedIdentitiesOf(ALICE);
        verify(passwords).hasPassword(ALICE);
    }

    @Test
    void anOwnershipThatCannotBeReadErasesNothing() throws SQLException {

        // given
        var company = companyWithAlice();
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenThrow(new RestClientException("Keycloak down"));

        // when / then
        assertThatThrownBy(() -> accountErasure.erase(ALICE)).isInstanceOf(RestClientException.class);
        assertThat(rows("identity_user", "user_id", company, ALICE)).isOne();
        assertThat(communities(company, ALICE)).isOne();
        verify(identityAccounts, never()).deleteAccount(any());
    }

    @Test
    void aLinkJoinerExportsInsideTheCompany() throws SQLException {

        // given
        var company = companyWithAlice();

        // when / then
        assertThat(get("data-rights", company)).hasStatusOk().bodyJson()
                .isEqualTo("{\"ownsAccount\":true,\"canExport\":true}");
        assertThat(get("data-export", company)).hasStatusOk().hasHeader("Content-Type", "application/zip");
    }

    @Test
    void somebodyTheCompanyVouchesForOwnsTheirAccountButDoesNotExport() throws SQLException {

        // given
        var company = companyWithAlice();
        connect(company, "export");
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google", alias(company, "export")));

        // when / then
        assertThat(get("data-rights", company)).hasStatusOk().bodyJson()
                .isEqualTo("{\"ownsAccount\":true,\"canExport\":false}");
        assertThat(get("data-export", company)).hasStatus(403);
    }

    private void assertBlockedBy(String company) {

        assertThat(accountErasure.preflight(ALICE).blockers())
                .containsExactly(new ErasureBlocker(BlockerKind.ENTERPRISE_MEMBERSHIP, company, "Northwind", null));
        assertThatThrownBy(() -> accountErasure.erase(ALICE)).isInstanceOf(ConflictException.class);
        verify(identityAccounts, never()).deleteAccount(any());
    }

    private MvcTestResult get(String resource, String company) {

        return mvc.get().uri("/axonia/me/" + resource).with(aliceIn(company)).exchange();
    }

    private static RequestPostProcessor aliceIn(String company) {

        return jwt().jwt(token -> token.subject(ALICE).claim("org", company).claim("name", "Alice").claim("email",
                "alice@example.test"));
    }

    private String companyWithAlice() throws SQLException {

        var company = company();
        member(company, ALICE);
        when(membershipSource.membershipsFor(ALICE))
                .thenReturn(List.of(new OrganizationMembership(company, "Northwind")));
        SecurityContextHolder.clearContext();
        return company;
    }

    private static void departed(String company) throws SQLException {

        asOwner("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) VALUES ('%s', '%s', "
                .formatted(company, ALICE) + "'REMOVED', now())");
    }

    private static String alias(String company, String name) {

        return company + "-" + name;
    }

    /** A connection with a second domain, whose alias stands on its route alone. */
    private static void connect(String company, String name) throws SQLException {

        asOwner("INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                + "keycloak_idp_alias, health, provider, created_at, updated_at, version) VALUES ('%s', 'OIDC', "
                        .formatted(company)
                + "'Company login', 'ENABLED', '', '%s', 'HEALTHY', 'GENERIC_OIDC', now(), now(), 0)"
                        .formatted(alias(company, name)));
        asOwner("INSERT INTO sso_connection_domain (sso_connection_id, organization_id, domain, keycloak_idp_alias, "
                + "created_at, updated_at, version) SELECT id, organization_id, '%s.example', '%s--second', now(), "
                        .formatted(alias(company, name), alias(company, name))
                + "now(), 0 FROM sso_connection WHERE organization_id = '%s'".formatted(company));
    }
}

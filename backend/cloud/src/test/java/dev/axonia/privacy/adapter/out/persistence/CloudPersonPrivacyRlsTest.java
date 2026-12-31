package dev.axonia.privacy.adapter.out.persistence;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.shared.api.security.CurrentToken;

import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.COMMUNITY_SLUG;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.EMAIL;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.NAME;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.ONBOARDING_PATH;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.ORGANIZATION;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.ORGANIZATION_PROFILE_NAME;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.SUBJECT;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.TENANT_PROFILE;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.entryNamed;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.signedInWithNoOrganization;
import static dev.axonia.privacy.adapter.out.persistence.PersonPrivacyFixtures.unzip;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code PersonPrivacyRlsTest} with the person-rooted rows only closed modules hold: the platform account, the ring and
 * the retired payment rows. The export carries them, and the erasure removes them, as {@code axonia_app} through the
 * real request stack.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CloudPersonPrivacyRlsTest extends RoleConnectedTestSupport {

    @Autowired
    private MockMvcTester mvc;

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
    void seedAPersonWithNoOrganization() throws SQLException {

        CurrentToken.setAllowDefaultFallback(false);
        when(memberships.membershipsFor(SUBJECT)).thenReturn(List.of());
        asOwner("INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) VALUES ('"
                + SUBJECT + "', '" + EMAIL + "', '" + NAME + "', now(), now())");
        asOwner("INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                + "updated_at) VALUES ('" + SUBJECT
                + "', 'GOLD', DATE '2026-09-17', true, 'EUR', now(), now(), now())");
        asOwner("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES ('" + SUBJECT
                + "', 'TEAL', now(), now())");
        asOwner(ONBOARDING_PATH);
        asOwner(TENANT_PROFILE);
    }

    @AfterEach
    void removeWhatThisClassWrote() throws SQLException {

        CurrentToken.setAllowDefaultFallback(true);
        SecurityContextHolder.clearContext();
        asOwner("DELETE FROM platform_account WHERE subject = '" + SUBJECT + "'");
        asOwner("DELETE FROM person_ring WHERE subject = '" + SUBJECT + "'");
        asOwner("DELETE FROM standing WHERE subject = '" + SUBJECT + "'");
        asOwner("DELETE FROM onboarding_path WHERE subject = '" + SUBJECT + "'");
        asOwner("DELETE FROM identity_user WHERE organization_id = '" + ORGANIZATION + "'");
    }

    @Test
    void anExportCarriesThePlatformAccountAndTheStandingBesideTheOpenData() throws IOException {

        // when
        var actual = mvc.get().uri("/axonia/me/data-export").with(signedInWithNoOrganization()).exchange();

        // then
        assertThat(actual).hasStatusOk();
        var entries = unzip(actual.getResponse().getContentAsByteArray());
        assertThat(entries.keySet()).map(name -> name.substring(name.indexOf('/') + 1)).containsExactlyInAnyOrder(
                "identity.json", "ring.json", "standing.json", "onboarding.json", "index.html", "manifest.json");
        assertThat(entries).hasEntrySatisfying(entryNamed(entries, "identity.json"), identity -> assertThat(identity)
                .contains(EMAIL, NAME).doesNotContain("identity_user", ORGANIZATION_PROFILE_NAME));
        assertThat(entries).hasEntrySatisfying(entryNamed(entries, "ring.json"),
                ring -> assertThat(ring).contains("TEAL"));
        assertThat(entries).hasEntrySatisfying(entryNamed(entries, "standing.json"),
                standing -> assertThat(standing).contains("GOLD"));
        assertThat(entries).hasEntrySatisfying(entryNamed(entries, "onboarding.json"),
                onboarding -> assertThat(onboarding).contains(COMMUNITY_SLUG));
        assertThat(entries.values()).noneSatisfy(content -> assertThat(content).contains(SUBJECT));
    }

    @Test
    void anErasureRemovesThePlatformAccountAndTheStanding() throws SQLException {

        // when
        var actual = mvc.delete().uri("/axonia/me/account").with(signedInWithNoOrganization()).exchange();

        // then
        assertThat(actual).hasStatus(204);
        assertThat(personRootedRowsLeft()).isZero();
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '" + ORGANIZATION + "'"))
                .as("a tenant's row is the tenant's erasure to make, not this one's").isOne();
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    @Test
    void anErasureWhoseIdentityProviderDeletionFailsHasAlreadyRemovedTheClosedRows() throws SQLException {

        // given
        doThrow(new IllegalStateException("keycloak down")).when(identityAccounts).deleteAccount(SUBJECT);

        // when
        var actual = mvc.delete().uri("/axonia/me/account").with(signedInWithNoOrganization()).exchange();

        // then
        assertThat(actual).hasStatus(502).bodyJson().extractingPath("$.code").isEqualTo("ACCOUNT_ERASURE_INCOMPLETE");
        assertThat(personRootedRowsLeft()).isZero();
    }

    private static long personRootedRowsLeft() throws SQLException {

        return countAsOwner("SELECT (SELECT count(*) FROM platform_account WHERE subject = '" + SUBJECT + "')"
                + " + (SELECT count(*) FROM person_ring WHERE subject = '" + SUBJECT + "')"
                + " + (SELECT count(*) FROM standing WHERE subject = '" + SUBJECT + "')"
                + " + (SELECT count(*) FROM onboarding_path WHERE subject = '" + SUBJECT + "')");
    }
}

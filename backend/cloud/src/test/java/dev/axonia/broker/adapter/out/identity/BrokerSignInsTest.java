package dev.axonia.broker.adapter.out.identity;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.application.HubMemberships;
import dev.axonia.broker.application.SuccessionRecorder;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class BrokerSignInsTest {

    private static final String TENANT = "11111111-1111-1111-1111-111111111111";

    private static final IdentityClaims ALICE = IdentityClaims.builder().userId("alice-sub").organizationId("default")
            .displayName("Alice Anderson").email("alice@axonia.dev").build();

    private static final IdentityClaims NOMAD = IdentityClaims.builder().userId("nomad-sub").displayName("Nomad Nobody")
            .email("nomad@example.test").build();

    @Mock
    private SuccessionRecorder successionRecorder;

    @Mock
    private EntraTenantProof entraTenantProof;

    @Mock
    private PlatformAccounts platformAccounts;

    @Mock
    private OrganizationRegistry registry;

    @Mock
    private HubMemberships memberships;

    @Mock
    private AccountOwnership ownership;

    @InjectMocks
    private BrokerSignIns sut;

    @BeforeEach
    void authenticateThroughBroker() {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject("alice-sub").claim("org", "default")
                .claim("identity_provider", "default-entra").claim("entra_tid", TENANT).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void offersTheSignInToTheSuccessionRecordWithTheAliasItCameThrough() {

        // when
        sut.beforeProvisioning(ALICE);

        // then
        verify(successionRecorder).recordFromSignIn("default", "default-entra", "alice-sub", "alice@axonia.dev");
    }

    /**
     * The record reaches over the network to Keycloak, and the member asked for a page rather than for a record. A
     * broker that is down would otherwise 500 every request of every member of a migrating customer, on a call none of
     * them made.
     */
    @Test
    void aBrokerFailureRecordingASuccessionMatchDoesNotFailTheSignIn() {

        // given
        doThrow(new RestClientException("broker down")).when(successionRecorder).recordFromSignIn(any(), any(), any(),
                any());

        // when / then
        assertThatCode(() -> sut.beforeProvisioning(ALICE)).doesNotThrowAnyException();
    }

    /**
     * The provisioning window debounces without coordinating, so the several API calls a single page load fires all
     * attempt the insert. {@code uq_sso_succession_link} refuses every one but the first, and the member whose page
     * load it was must not see that.
     */
    @Test
    void aDuplicateSuccessionRecordDoesNotFailTheSignIn() {

        // given
        doThrow(new DuplicateKeyException("uq_sso_succession_link")).when(successionRecorder).recordFromSignIn(any(),
                any(), any(), any());

        // when / then
        assertThatCode(() -> sut.beforeProvisioning(ALICE)).doesNotThrowAnyException();
    }

    /**
     * A brokered sign-in is the only moment axonia learns something about a customer's Microsoft directory that the
     * administrator who typed it did not choose. Both claims come off the Keycloak-signed token rather than anything
     * the caller sends.
     */
    @Test
    void offersTheBrokeredSignInAsProofOfTheEntraDirectory() {

        // when
        sut.afterProvisioning(ALICE);

        // then
        verify(entraTenantProof).recordProofFromSignIn("default", "default-entra", TENANT);
    }

    /** A fresh sign-in names no Organization even for a member of a hub, and is recorded without asking who owns it. */
    @Test
    void recordsTheAccountOfASignInThatNamesNoOrganization() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenReturn(true);

        // when
        sut.signedIn(NOMAD);

        // then
        verify(platformAccounts).recordSignIn(NOMAD);
        verifyNoInteractions(ownership);
    }

    /** The identity provider no longer lists a company that switched somebody off, and their login stays its own. */
    @Test
    void anOrganizationlessSignInWithNoMembershipLeftRecordsNoAccountUnlessThePersonOwnsIt() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenReturn(false);
        when(ownership.ownedByPerson("nomad-sub")).thenReturn(false);

        // when
        sut.signedIn(NOMAD);

        // then
        verifyNoInteractions(platformAccounts);
    }

    @Test
    void anOrganizationlessSignInOfWorkforceThatOwnsItsAccountRecordsIt() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenReturn(false);
        when(ownership.ownedByPerson("nomad-sub")).thenReturn(true);

        // when
        sut.signedIn(NOMAD);

        // then
        verify(platformAccounts).recordSignIn(NOMAD);
    }

    @Test
    void anOwnedAccountSurvivesSeveralSignInsWhenACompanyIsTheOnlyMembership() {

        // given
        givenKind(OrganizationKind.ENTERPRISE);
        when(ownership.ownedByPerson("alice-sub")).thenReturn(true);

        // when
        sut.signedIn(ALICE);
        sut.signedIn(ALICE);

        // then
        verify(platformAccounts, times(2)).recordSignIn(ALICE);
        verifyNoMoreInteractions(platformAccounts);
    }

    @Test
    void nothingIsErasedWhenKeycloakDoesNotAnswer() {

        // given
        givenKind(OrganizationKind.ENTERPRISE);
        when(ownership.ownedByPerson("alice-sub")).thenThrow(new RestClientException("Keycloak down"));

        // when / then
        assertThatCode(() -> sut.signedIn(ALICE)).doesNotThrowAnyException();
        verifyNoInteractions(platformAccounts);
    }

    @Test
    void nothingIsRecordedForWorkforceWhenKeycloakDoesNotAnswer() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenReturn(false);
        when(ownership.ownedByPerson("nomad-sub")).thenThrow(new RestClientException("Keycloak down"));

        // when / then
        assertThatCode(() -> sut.signedIn(NOMAD)).doesNotThrowAnyException();
        verifyNoInteractions(platformAccounts);
    }

    /**
     * Every enterprise member's fresh sign-in names no Organization, so the token cannot say who is workforce; the
     * identity provider's memberships can.
     */
    @Test
    void anOrganizationlessSignInOfAnEnterprisesWorkforceRecordsNoAccount() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenReturn(false);

        // when
        sut.signedIn(NOMAD);

        // then
        verifyNoInteractions(platformAccounts);
    }

    /** Unable to tell workforce from a person, nothing is recorded, and the caller's sign-in is unaffected. */
    @Test
    void aFailedMembershipReadRecordsNothingAndDoesNotFailTheSignIn() {

        // given
        when(memberships.belongsToAHub("nomad-sub")).thenThrow(new RestClientException("Keycloak down"));

        // when / then
        assertThatCode(() -> sut.signedIn(NOMAD)).doesNotThrowAnyException();
        verifyNoInteractions(platformAccounts);
    }

    @Test
    void recordsTheAccountOfASignInIntoAHub() {

        // given
        givenKind(OrganizationKind.HUB);

        // when
        sut.signedIn(ALICE);

        // then
        verify(platformAccounts).recordSignIn(ALICE);
        verifyNoInteractions(ownership);
    }

    /** Somebody whose only way in is a company's is that company's workforce, and their data leaves with it. */
    @Test
    void aCompanyLoginOnlyAccountIsErasedAsToday() {

        // given
        givenKind(OrganizationKind.ENTERPRISE);

        // when
        sut.signedIn(ALICE);

        // then
        verify(platformAccounts, never()).recordSignIn(any());
        verify(platformAccounts).eraseIfEnterpriseWorkforceOnly("alice-sub");
    }

    @Test
    void recordsNoAccountForAnOrganizationAbsentFromTheRegistry() {

        // given
        when(registry.organization("default")).thenReturn(Optional.empty());

        // when
        sut.signedIn(ALICE);

        // then
        verifyNoInteractions(platformAccounts);
    }

    /** The kind is read only to decide about the account, so a failed read costs the caller nothing either. */
    @Test
    void aFailedKindLookupDoesNotFailTheSignIn() {

        // given
        when(registry.organization("default")).thenThrow(new DataAccessResourceFailureException("database down"));

        // when / then
        assertThatCode(() -> sut.signedIn(ALICE)).doesNotThrowAnyException();
        verifyNoInteractions(platformAccounts);
    }

    /** Nothing the caller asked for depends on the account, so a database failure writing it costs them nothing. */
    @Test
    void aFailedAccountRecordDoesNotFailTheSignIn() {

        // given
        givenKind(OrganizationKind.HUB);
        doThrow(new DataAccessResourceFailureException("database down")).when(platformAccounts).recordSignIn(ALICE);

        // when / then
        assertThatCode(() -> sut.signedIn(ALICE)).doesNotThrowAnyException();
    }

    private void givenKind(OrganizationKind kind) {

        when(registry.organization("default"))
                .thenReturn(Optional.of(Organization.builder().id("default").name("default").kind(kind)
                        .lifecycleState(OrganizationLifecycleState.ACTIVE).communicationsEnabled(true).build()));
    }
}

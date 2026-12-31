package dev.axonia.privacy.adapter.in.web;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.client.RestClientException;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.FakeRateLimitStore;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.privacy.api.spi.PersonRights;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.privacy.application.AccountErasureIncompleteException;
import dev.axonia.privacy.application.DataExport;
import dev.axonia.privacy.application.ErasureBlocker;
import dev.axonia.privacy.application.ErasureBlocker.BlockerKind;
import dev.axonia.privacy.application.ErasurePreflight;
import dev.axonia.privacy.application.ExportLabels;
import dev.axonia.privacy.application.ExportPackageNames;
import dev.axonia.privacy.application.MemberDataRights;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.ratelimit.RateLimiters;
import dev.axonia.shared.api.security.CurrentToken;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@CoreWebMvcTest(controllers = PrivacyController.class)
@Import({ExportDownload.class, ExportPackageNames.class, PrivacyControllerTest.FixedClockConfig.class})
class PrivacyControllerTest extends ControllerTestSupport {

    private static final String DEFAULT_TEST_ORG = "default";

    @MockitoBean
    private AccountErasure accountErasure;

    @MockitoBean
    private DataExport dataExport;

    @MockitoBean
    private OrganizationRegistry organizations;

    @MockitoBean
    private MemberDataRights memberDataRights;

    @MockitoBean
    private ExportLabels exportLabels;

    private final PersonRights rights = mock(PersonRights.class);

    @Test
    void preflightReportsBlockersWithoutErasingAnything() {

        // given
        when(accountErasure.preflight(DEFAULT_TEST_USER)).thenReturn(new ErasurePreflight(false,
                List.of(new ErasureBlocker(BlockerKind.SOLE_OWNER, "acme-hub", "Acme Hub", "Rust Practitioners"))));

        // when
        var actual = mvc.get().uri("/axonia/me/account/erasure-preflight");

        // then
        actual.assertThat().hasStatus(200).bodyJson().extractingPath("$.permitted").isEqualTo(false);
        actual.assertThat().bodyJson().extractingPath("$.blockers[0].communityName").isEqualTo("Rust Practitioners");
        actual.assertThat().bodyJson().extractingPath("$.blockers[0].organizationName").isEqualTo("Acme Hub");
        verify(accountErasure, never()).erase(any());
    }

    /**
     * {@code DEFAULT_TEST_USER} is also the forged default subject, so asserting against it alone would pass even if
     * the controller hardcoded that literal instead of reading the token. Forges a distinct subject, and rides a decoy
     * {@code ?subject=} query parameter the controller has no parameter to bind - pinning that the id can only ever
     * come from the token, not from anywhere an attacker could reach.
     */
    @Test
    void deleteErasesTheCallersOwnAccountAndNobodyElses() {

        // when
        var actual = mvc.delete().uri("/axonia/me/account").param("subject", "victim")
                .with(jwt().jwt(token -> token.subject("real-caller").claim("org", "acme")));

        // then
        actual.assertThat().hasStatus(204);
        verify(accountErasure).erase("real-caller");
        verify(accountErasure, never()).erase("victim");
    }

    @Test
    void deleteIsRejectedForAnAnonymousCaller() {

        // when
        var actual = mvc.delete().uri("/axonia/me/account").with(anonymous());

        // then
        actual.assertThat().hasStatus(401);
    }

    /**
     * The most likely real-world failure of this endpoint: a guard still bites on the re-check inside
     * {@code AccountErasure.erase}. Pins that {@link ConflictException} reaches the root {@code GlobalExceptionHandler}
     * as 409 rather than being shadowed - or swallowed - by {@link PrivacyExceptionHandler}, which is registered on
     * this same controller for a different exception type.
     */
    @Test
    void deleteMapsAStillBitingGuardToConflict() {

        // given
        doThrow(new ConflictException("ACCOUNT_ERASURE_BLOCKED", "Account cannot be erased: SOLE_OWNER (acme-hub)"))
                .when(accountErasure).erase(DEFAULT_TEST_USER);

        // when
        var actual = mvc.delete().uri("/axonia/me/account");

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("ACCOUNT_ERASURE_BLOCKED");
    }

    @Test
    void deleteMapsAnIncompleteErasureToBadGateway() {

        // given - every Organization's data is already erased; only the identity-provider deletion remains
        doThrow(new AccountErasureIncompleteException(DEFAULT_TEST_USER, 2, new RuntimeException("kc down")))
                .when(accountErasure).erase(DEFAULT_TEST_USER);

        // when
        var actual = mvc.delete().uri("/axonia/me/account");

        // then - not 500: the data really is gone, only a retryable cleanup step is outstanding
        actual.assertThat().hasStatus(502).bodyJson().extractingPath("$.code").isEqualTo("ACCOUNT_ERASURE_INCOMPLETE");
    }

    @Test
    void aMemberWhoExercisesTheirOwnRightsMayExport() {

        // given
        givenTheOrganization(true);
        when(rights.ownsAccount()).thenReturn(true);

        // when / then
        assertDataRights(mvc.get().uri("/axonia/me/data-rights").exchange(), true, true);
    }

    @Test
    void anAccountOfTheOrganizationHasNoDataRightsOfItsOwn() {

        // given
        givenTheOrganization(false);

        // when / then
        assertDataRights(mvc.get().uri("/axonia/me/data-rights").exchange(), false, false);
    }

    @Test
    void somebodyWhoOwnsTheirAccountMayStillBeRefusedTheExport() {

        // given
        givenTheOrganization(false);
        when(rights.ownsAccount()).thenReturn(true);

        // when / then
        assertDataRights(mvc.get().uri("/axonia/me/data-rights").exchange(), true, false);
    }

    @Test
    void aPersonWithNoOrganizationMayAlwaysExport() {

        // given
        when(memberDataRights.of("nomad")).thenReturn(rights);

        // when
        var actual = mvc.get().uri("/axonia/me/data-rights").with(jwt().jwt(token -> token.subject("nomad")))
                .exchange();

        // then
        assertDataRights(actual, false, true);
        verify(rights, never()).exercisedIn(any());
        verifyNoInteractions(organizations);
    }

    @Test
    void dataRightsThatCannotBeReadAreAnErrorAndNeverANo() {

        // given
        givenTheOrganization(true);
        when(rights.ownsAccount()).thenThrow(new RestClientException("down"));

        // when / then
        assertThat(mvc.get().uri("/axonia/me/data-rights").exchange()).hasFailed();
    }

    @Test
    void dataRightsAreRejectedForAnAnonymousCaller() {

        assertThat(mvc.get().uri("/axonia/me/data-rights").with(anonymous()).exchange()).hasStatus(401);
    }

    @Test
    void aLinkJoinerExportsInsideACompany() throws Exception {

        // given
        givenTheOrganization(true);

        // when
        var actual = mvc.get().uri("/axonia/me/data-export");

        // then
        actual.assertThat().hasStatus(200).hasHeader("Content-Type", "application/zip").hasHeader("Content-Disposition",
                "attachment; filename=\"axonia-export-Default-Engineering-Hub-2026-07-27.zip\"");
        verify(dataExport).writeTo(eq(new ExportScope.OneMember(DEFAULT_TEST_ORG, DEFAULT_TEST_USER)), any());
    }

    /**
     * Matching the erasure surface: where the Organization exercises its members' data rights, as an enterprise's
     * administrator does, the member does not export it themselves.
     */
    @Test
    void aCompanyLoginOnlyMemberIsRefused() {

        // given
        givenTheOrganization(false);

        // when
        var actual = mvc.get().uri("/axonia/me/data-export");

        // then
        actual.assertThat().hasStatus(403);
        verifyNoInteractions(dataExport);
    }

    /**
     * An Organization the registry does not hold exercises nothing, so its policy is never asked and the member's own
     * export is not refused; the package, with no name to go by, takes the generic one.
     */
    @Test
    void exportMyDataIsNotRefusedForAnOrganizationTheRegistryDoesNotHold() throws Exception {

        // given
        when(organizations.organization(DEFAULT_TEST_ORG)).thenReturn(Optional.empty());

        // when
        var actual = mvc.get().uri("/axonia/me/data-export");

        // then
        actual.assertThat().hasStatus(200).hasHeader("Content-Disposition",
                "attachment; filename=\"axonia-export-organization-2026-07-27.zip\"");
        verify(dataExport).writeTo(eq(new ExportScope.OneMember(DEFAULT_TEST_ORG, DEFAULT_TEST_USER)), any());
        verifyNoInteractions(rights);
    }

    /**
     * A token that names no Organization belongs to somebody who signed in and joined nothing. They are not refused -
     * axonia still holds their account - and nothing about their export is looked up in an Organization they do not
     * have. The dev profile's fallback resolves a missing claim to {@code default} for Organization-scoped reads; it
     * must not decide who this person is, so it is on here and the export is still theirs alone.
     */
    @Test
    void exportMyDataHandsAPersonWithNoOrganizationTheirOwnData() throws Exception {

        // given
        CurrentToken.setAllowDefaultFallback(true);

        // when
        var actual = mvc.get().uri("/axonia/me/data-export").with(jwt().jwt(token -> token.subject("nomad")));

        // then
        actual.assertThat().hasStatus(200).hasHeader("Content-Disposition",
                "attachment; filename=\"axonia-export-personal-2026-07-27.zip\"");
        verify(dataExport).writeTo(eq(new ExportScope.Person("nomad")), any());
        verifyNoInteractions(organizations);
    }

    @Test
    void deleteErasesAPersonWithNoOrganization() {

        // given
        CurrentToken.setAllowDefaultFallback(false);

        // when
        var actual = mvc.delete().uri("/axonia/me/account").with(jwt().jwt(token -> token.subject("nomad")));

        // then
        actual.assertThat().hasStatus(204);
        verify(accountErasure).erase("nomad");
    }

    @AfterEach
    void restoreTheDevFallback() {

        CurrentToken.setAllowDefaultFallback(false);
    }

    private static void assertDataRights(MvcTestResult actual, boolean ownsAccount, boolean canExport) {

        assertThat(actual).hasStatusOk().bodyJson()
                .isEqualTo("{\"ownsAccount\":%s,\"canExport\":%s}".formatted(ownsAccount, canExport));
    }

    private void givenTheOrganization(boolean exercisedByMember) {

        when(organizations.organization(DEFAULT_TEST_ORG)).thenReturn(
                Optional.of(Organization.builder().id(DEFAULT_TEST_ORG).name("Default Engineering Hub").build()));
        when(memberDataRights.of(DEFAULT_TEST_USER)).thenReturn(rights);
        when(rights.exercisedIn(DEFAULT_TEST_ORG)).thenReturn(exercisedByMember);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfig {

        @Bean
        Clock clock() {

            return Clock.fixed(Instant.parse("2026-07-27T12:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        RateLimiters rateLimiters() {

            return new RateLimiters(new FakeRateLimitStore(), new SimpleMeterRegistry());
        }
    }
}

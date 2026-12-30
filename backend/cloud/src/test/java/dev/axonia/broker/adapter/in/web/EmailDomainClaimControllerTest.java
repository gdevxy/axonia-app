package dev.axonia.broker.adapter.in.web;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.application.EmailDomainClaim;
import dev.axonia.broker.application.EmailDomainClaims;
import dev.axonia.broker.application.EmailDomainVerificationRateLimiter;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.ratelimit.RateLimitDecision;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@WebMvcTest(controllers = EmailDomainClaimController.class)
class EmailDomainClaimControllerTest extends ControllerTestSupport {

    private static final EmailDomainClaim CLAIM = new EmailDomainClaim("acme.example",
            "_axonia-verification.acme.example", "axonia-domain-verification=0123456789abcdef0123456789abcdef",
            Instant.parse("2026-08-27T10:15:30Z"), "DNS_TXT");

    @MockitoBean
    private EmailDomainClaims claims;

    @MockitoBean
    private AuthorizationGate gate;

    @MockitoBean
    private ClaimsReader claimsReader;

    @MockitoBean
    private EmailDomainVerificationRateLimiter verificationRateLimiter;

    @BeforeEach
    void setUp() {

        when(claimsReader.read()).thenReturn(IdentityClaims.builder().organizationId("default").userId("u1").build());
        when(verificationRateLimiter.allow("default")).thenReturn(RateLimitDecision.allow());
    }

    @Test
    void list_returns200WithTheRecordToPublish() {

        // given
        when(claims.claimsOf("default")).thenReturn(List.of(CLAIM));

        // when
        var actual = mvc.get().uri("/axonia/sso/email-domains");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$[0].recordValue")
                .isEqualTo("axonia-domain-verification=0123456789abcdef0123456789abcdef");
        verify(gate).requirePermission(SsoAccess.READ);
    }

    @Test
    void list_withoutSsoRead_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.READ);

        // then
        mvc.get().uri("/axonia/sso/email-domains").assertThat().hasStatus(403);
        verify(claims, never()).claimsOf(any());
    }

    @Test
    void start_returns201AndClaimsForTheCallersOrganization() {

        // given
        when(claims.startClaim("default", "acme.example")).thenReturn(CLAIM);

        // when
        var actual = mvc.post().uri("/axonia/sso/email-domains").contentType(MediaType.APPLICATION_JSON)
                .content("{\"domain\":\"acme.example\"}");

        // then
        actual.assertThat().hasStatus(201).bodyJson().extractingPath("$.recordName")
                .isEqualTo("_axonia-verification.acme.example");
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void start_withoutADomain_returns400() {

        // when
        var actual = mvc.post().uri("/axonia/sso/email-domains").contentType(MediaType.APPLICATION_JSON)
                .content("{\"domain\":\"  \"}");

        // then
        actual.assertThat().hasStatus(400);
        verify(claims, never()).startClaim(any(), any());
    }

    @Test
    void start_withoutSsoWrite_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        mvc.post().uri("/axonia/sso/email-domains").contentType(MediaType.APPLICATION_JSON)
                .content("{\"domain\":\"acme.example\"}").assertThat().hasStatus(403);
        verify(claims, never()).startClaim(any(), any());
    }

    @Test
    void verify_reportsARecordThatIsNotPublishedYetAsAnOrdinaryNotYet() {

        // given - DNS propagation is not a failure, so an unpublished record is 200 with verified false
        when(claims.verify("default", "acme.example")).thenReturn(false);

        // when
        var actual = mvc.post().uri("/axonia/sso/email-domains/acme.example/verify");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.verified").isEqualTo(false);
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void verify_reportsAPublishedRecordAsVerified() {

        // given
        when(claims.verify("default", "acme.example")).thenReturn(true);

        // then
        mvc.post().uri("/axonia/sso/email-domains/acme.example/verify").assertThat().hasStatusOk().bodyJson()
                .extractingPath("$.verified").isEqualTo(true);
    }

    @Test
    void verify_beyondTheBudget_returns429WithARetryAfter() {

        // given - the resolver call is outbound I/O, so an unmetered check is a way to spend the application's
        // request threads on names whose nameservers never answer
        when(verificationRateLimiter.allow("default")).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(30)));

        // when
        var actual = mvc.post().uri("/axonia/sso/email-domains/acme.example/verify");

        // then
        actual.assertThat().hasStatus(429).headers().hasValue("Retry-After", "30");
        verify(claims, never()).verify(any(), any());
    }

    @Test
    void verify_withoutSsoWrite_spendsNoBudget() {

        // given - the budget belongs to the Organization, so a caller who may not write must not be able to drain it
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        mvc.post().uri("/axonia/sso/email-domains/acme.example/verify").assertThat().hasStatus(403);
        verify(verificationRateLimiter, never()).allow(any());
    }

    @Test
    void verifyViaDirectory_reportsAPublishedTenantAsVerified() {

        // given
        when(claims.verifyViaDirectory("default", "acme.onmicrosoft.com")).thenReturn(true);

        // then
        mvc.post().uri("/axonia/sso/email-domains/acme.onmicrosoft.com/verify-via-directory").assertThat().hasStatusOk()
                .bodyJson().extractingPath("$.verified").isEqualTo(true);
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void verifyViaDirectory_beyondTheBudget_returns429WithARetryAfter() {

        // given - the directory call is outbound I/O too, so it spends the same budget as the DNS check
        when(verificationRateLimiter.allow("default")).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(30)));

        // when
        var actual = mvc.post().uri("/axonia/sso/email-domains/acme.onmicrosoft.com/verify-via-directory");

        // then
        actual.assertThat().hasStatus(429).headers().hasValue("Retry-After", "30");
        verify(claims, never()).verifyViaDirectory(any(), any());
    }

    @Test
    void verifyViaDirectory_withoutSsoWrite_spendsNoBudget() {

        // given - the budget belongs to the Organization, so a caller who may not write must not be able to drain it
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        mvc.post().uri("/axonia/sso/email-domains/acme.onmicrosoft.com/verify-via-directory").assertThat()
                .hasStatus(403);
        verify(verificationRateLimiter, never()).allow(any());
    }

    @Test
    void revoke_returns204AndDropsTheClaim() {

        // when
        var actual = mvc.delete().uri("/axonia/sso/email-domains/acme.example");

        // then
        actual.assertThat().hasStatus(204);
        verify(claims).revoke("default", "acme.example");
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void revoke_withoutSsoWrite_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        mvc.delete().uri("/axonia/sso/email-domains/acme.example").assertThat().hasStatus(403);
        verify(claims, never()).revoke(any(), any());
    }
}

package dev.axonia.broker.adapter.in.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.application.EmailDomainClaim;
import dev.axonia.broker.application.EmailDomainClaims;
import dev.axonia.broker.application.EmailDomainVerificationRateLimiter;
import dev.axonia.broker.application.SsoConnectionService;
import dev.axonia.broker.domain.EmailDomainRateLimitedException;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.identity.api.ClaimsReader;

/**
 * REST surface for proving that an Organization owns the email domains its SSO connections route.
 *
 * <p>
 * Gated here rather than in {@link EmailDomainClaims}, which takes the Organization as an argument so that
 * {@link SsoConnectionService} can ask for a specific tenant's verified domains without going through a caller's
 * claims. This controller is the only place where "the caller's Organization" is resolved.
 */
@RestController
@RequestMapping("/${spring.application.name}/sso/email-domains")
class EmailDomainClaimController {

    private final EmailDomainClaims claims;
    private final AuthorizationGate gate;
    private final ClaimsReader claimsReader;
    private final EmailDomainVerificationRateLimiter verificationRateLimiter;

    EmailDomainClaimController(EmailDomainClaims claims, AuthorizationGate gate, ClaimsReader claimsReader,
            EmailDomainVerificationRateLimiter verificationRateLimiter) {
        this.claims = claims;
        this.gate = gate;
        this.claimsReader = claimsReader;
        this.verificationRateLimiter = verificationRateLimiter;
    }

    /** Every domain the caller's Organization has claimed, with the record to publish. Requires {@code sso:read}. */
    @GetMapping
    List<EmailDomainClaim> list() {

        gate.requirePermission(SsoAccess.READ);
        return claims.claimsOf(organizationId());
    }

    /**
     * Claims a domain and returns the TXT record that proves it, or returns the claim that already exists. Requires
     * {@code sso:write}.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    EmailDomainClaim start(@Valid @RequestBody StartClaimRequest request) {

        gate.requirePermission(SsoAccess.WRITE);
        return claims.startClaim(organizationId(), request.domain());
    }

    /**
     * Reads the claim's TXT record and marks the domain proved when it is published. Requires {@code sso:write}. A
     * record that is not there yet answers {@code verified: false} rather than an error: DNS propagation is not a
     * failure.
     *
     * <p>
     * The only endpoint here that makes an outbound network call, so the only one carrying a budget. The limiter runs
     * after the permission check, so a caller who may not write never spends the Organization's budget.
     */
    @PostMapping("/{domain}/verify")
    VerificationResult verify(@PathVariable String domain) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = organizationId();
        var attempt = verificationRateLimiter.allow(organizationId);
        if (!attempt.allowed()) {
            throw new EmailDomainRateLimitedException(attempt);
        }
        return new VerificationResult(claims.verify(organizationId, domain));
    }

    /**
     * Proves the domain through the directory that issued it, for an Organization that has proved a Microsoft directory
     * by signing in through one of its connections. Requires {@code sso:write}.
     *
     * <p>
     * This is the only path by which a {@code *.onmicrosoft.com} domain can ever be proved: Microsoft operates that
     * zone and delegates no part of a tenant subdomain, so the TXT record {@code verify} looks for is unpublishable
     * there by construction.
     *
     * <p>
     * Spends the same budget as {@code verify} and for the same reason: it is an outbound lookup against a name the
     * caller chose. The limiter runs after the permission check, so a caller who may not write never spends the
     * Organization's budget.
     */
    @PostMapping("/{domain}/verify-via-directory")
    VerificationResult verifyViaDirectory(@PathVariable String domain) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = organizationId();
        var attempt = verificationRateLimiter.allow(organizationId);
        if (!attempt.allowed()) {
            throw new EmailDomainRateLimitedException(attempt);
        }
        return new VerificationResult(claims.verifyViaDirectory(organizationId, domain));
    }

    /** Drops the claim. The domain stops routing at once and is free for another Organization to prove. */
    @DeleteMapping("/{domain}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable String domain) {

        gate.requirePermission(SsoAccess.WRITE);
        claims.revoke(organizationId(), domain);
    }

    private String organizationId() {

        return claimsReader.read().organizationId();
    }

    // ── Controller-local DTOs ──────────────────────────────────────────────────

    record StartClaimRequest(@NotBlank @Size(max = 253) String domain) {
    }

    record VerificationResult(boolean verified) {
    }
}

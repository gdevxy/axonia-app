package dev.axonia.broker.application;

import java.time.Clock;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.EmailDomainClaimStore;
import dev.axonia.broker.domain.EmailDomainClaimRecord;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;

/**
 * The single write a domain verification makes, in a transaction of its own, whichever proof earned it.
 *
 * <p>
 * Separate from {@link EmailDomainClaims} because of what must <em>not</em> be inside that transaction. Verification
 * resolves a DNS name the tenant chose, over the network, bounded at a couple of seconds per configured nameserver.
 * Stamping from inside a transactional {@code verify} held a pooled database connection across that call - this
 * application has no {@code LazyConnectionDataSourceProxy}, and Hikari's pool is 16 - so an administrator claiming
 * names whose nameservers never answer could park the whole pool, for every tenant, from a handful of concurrent
 * requests. A private method on {@code EmailDomainClaims} could not have fixed it: a self-invocation never passes
 * through the transactional proxy, so the annotation would have been quietly inert.
 *
 * <p>
 * What makes the writes below transactional is that their callers cross a bean boundary to reach them, not their
 * visibility: since Spring 6.0 the proxy honours {@code @Transactional} on any non-private method.
 * {@code EmailDomainClaimsTest} and {@code DirectoryDomainProofTest} assert the attribute Spring resolves at runtime
 * rather than the annotation's presence, so the decoration cannot stand in for the effect.
 *
 * <p>
 * The claim is re-read here rather than handed in. Between the read that fed the lookup and this write it may have been
 * revoked, or revoked and re-claimed under a fresh token. Stamping the row the caller started with would resurrect a
 * revoked claim, or record as proved a token nobody published.
 */
@Component
@RequiredArgsConstructor
class EmailDomainProof {

    /** Recorded in {@code sso_email_domain_claim.proof_method}: a TXT record in the domain's own DNS zone. */
    static final String DNS_TXT = "DNS_TXT";

    /** Recorded in {@code sso_email_domain_claim.proof_method}: the Microsoft directory that issued the domain. */
    static final String MICROSOFT_DIRECTORY = "MICROSOFT_DIRECTORY";

    private final EmailDomainClaimStore repository;
    private final EmailDomainRelease release;
    private final Clock clock;

    /**
     * Marks the claim proved by its TXT record, and answers {@code false} when the claim it was asked about is no
     * longer the claim on file.
     *
     * <p>
     * {@code vouchedByConnectionId} is cleared, because a DNS proof stands on the zone and on nothing else. Leaving a
     * stale voucher behind would put the claim on {@link DirectoryDomainProof}'s revocation path, where a connection
     * being repointed would un-verify a domain whose record is still published.
     */
    @Transactional
    public boolean stamp(String organizationId, String domain, String provedToken) {

        var claim = repository.findByOrganizationIdAndDomain(organizationId, domain).orElse(null);
        if (claim == null || !claim.getToken().equals(provedToken)) {
            return false;
        }
        save(claim.toBuilder().verifiedAt(clock.instant()).proofMethod(DNS_TXT).vouchedByConnectionId(null).build(),
                domain);
        return true;
    }

    /**
     * Marks the claim proved by the directory {@code voucherConnectionId} has itself proved, and answers whether the
     * domain is verified afterwards.
     *
     * <p>
     * A claim some other method already proved is left exactly as it is, and answers {@code true} because it genuinely
     * is verified. Overwriting it would be a silent downgrade: a DNS proof stands on a record still published in the
     * zone, while this one stands on a connection whose stamp {@link EntraTenantProof#provedAtAfter} clears the moment
     * it is repointed. Re-stamping a TXT-proved domain would hand it to that revocation path and stop sign-in for a
     * domain the Organization provably owns. The test is "verified by something that is not this method" rather than
     * "verified {@code DNS_TXT}", so a proof method added later inherits the protection rather than the defect.
     */
    @Transactional
    public boolean stampVouched(String organizationId, String domain, Long voucherConnectionId) {

        var claim = repository.findByOrganizationIdAndDomain(organizationId, domain).orElse(null);
        if (claim == null) {
            return false;
        }
        if (claim.getVerifiedAt() != null && !MICROSOFT_DIRECTORY.equals(claim.getProofMethod())) {
            return true;
        }
        save(claim.toBuilder().verifiedAt(clock.instant()).proofMethod(MICROSOFT_DIRECTORY)
                .vouchedByConnectionId(voucherConnectionId).build(), domain);
        return true;
    }

    /**
     * The {@link DuplicateKeyException} is the cross-Organization exclusivity index firing. It can only be reached
     * where two Organizations both genuinely hold the domain - a subsidiary and its parent, say - because a tenant that
     * can neither publish under the domain nor prove its directory never gets this far.
     */
    private void save(EmailDomainClaimRecord stamped, String domain) {

        try {
            repository.save(stamped);
            release.due(stamped.getOrganizationId(), List.of(domain));
        } catch (DuplicateKeyException ex) {
            throw new ConflictException("EMAIL_DOMAIN_ALREADY_VERIFIED", "Email domain " + domain
                    + " is already verified by another Organization, so it cannot route sign-in here.");
        }
    }
}

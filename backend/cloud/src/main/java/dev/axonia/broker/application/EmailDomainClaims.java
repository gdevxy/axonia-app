package dev.axonia.broker.application;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.EmailDomainClaimStore;
import dev.axonia.broker.application.port.out.TxtRecords;
import dev.axonia.broker.domain.EmailDomainClaimRecord;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import lombok.RequiredArgsConstructor;

/**
 * Proof that an Organization owns the email domains it wants login routed by.
 *
 * <p>
 * The domains on an SSO connection are not merely descriptive: they are written into the Keycloak Organization as
 * domains that redirect to the connection's identity provider, so identity-first login sends every visitor with a
 * matching address at that tenant's identity provider. Nothing in the request establishes that the tenant owns the
 * namespace it is claiming, so a tenant could route {@code gmail.com}, or a competitor's real domain, at its own IdP -
 * and since Keycloak refuses the same domain in two Organizations, claiming one first also locks its real owner out of
 * onboarding entirely.
 *
 * <p>
 * The proof is a TXT record only the domain's DNS operator can publish. A claim mints a token, an administrator
 * publishes it at {@code _axonia-verification.<domain>}, and verification reads it back. Until then the claim exists
 * and the domain routes nobody: {@link dev.axonia.broker.application.SsoConnectionService} reconciles only the verified
 * subset, so a connection naming an unproved domain still saves and still brokers.
 *
 * <p>
 * {@link #verify} holds no transaction across the resolver call, and the reason is in {@link EmailDomainProof}. The
 * write is that class's, in a transaction of its own.
 *
 * <p>
 * Domains are normalised to lower case on the way in. That is not tidiness: the cross-Organization uniqueness of a
 * verified domain is a partial unique index over the {@code domain} column, and two casings of one name would be two
 * rows to it, which is exactly the pre-emption this class exists to prevent.
 */
@Component
@RequiredArgsConstructor
public class EmailDomainClaims {

    /** The DNS name a claim's proof is published at, prefixed to the claimed domain. */
    static final String RECORD_NAME_PREFIX = "_axonia-verification.";

    /** The fixed half of the TXT value, so a resolver's other TXT records are never mistaken for a proof. */
    static final String RECORD_VALUE_PREFIX = "axonia-domain-verification=";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 16 bytes rendered as 32 hex characters. */
    private static final int TOKEN_BYTES = 16;

    private static final int MAX_DOMAIN_LENGTH = 253;

    /**
     * The same ceiling {@code CreateSsoConnectionRequest} puts on one connection's {@code emailDomains}, so a claim
     * beyond it could never route anything anyway. It exists as an abuse bound rather than a product rule: every claim
     * row is a name an administrator can then ask the application to resolve, so an uncapped claim table is an uncapped
     * supply of outbound lookups.
     */
    private static final int MAX_CLAIMS_PER_ORGANIZATION = 20;

    /**
     * One DNS label's alphabet and length, and nothing about where a hyphen may sit. The obvious single pattern for a
     * whole domain nests a bounded quantifier inside a repeated group, which SpotBugs refuses as a denial-of-service
     * risk and is right to: this input is chosen by whoever is claiming the domain. Splitting the name and matching one
     * flat character class per label leaves nothing to backtrack over.
     */
    private static final Pattern LABEL = Pattern.compile("[a-z0-9-]{1,63}");

    private final EmailDomainClaimStore repository;
    private final TxtRecords txtRecords;
    private final EmailDomainProof proof;
    private final DirectoryDomainProof directoryProof;
    private final EmailDomainRelease release;

    /** Every domain this Organization has claimed, proved or not, so the UI can show what is still outstanding. */
    @Transactional(readOnly = true)
    public List<EmailDomainClaim> claimsOf(String organizationId) {

        return repository.findByOrganizationIdOrderByDomain(organizationId).stream().map(EmailDomainClaims::toModel)
                .toList();
    }

    /** The domains this Organization has proved. The only domains that may ever reach Keycloak. */
    @Transactional(readOnly = true)
    public List<ProvedDomain> provedDomainsOf(String organizationId) {

        return repository.findProved(organizationId).stream().map(EmailDomainClaimRecord::provedDomain).toList();
    }

    /**
     * Claims {@code domain} for this Organization and returns the record to publish, or returns the claim that already
     * exists. The token is minted once and never rotated, so an administrator who reopens the page is not left choosing
     * between two TXT values.
     */
    @Transactional
    public EmailDomainClaim startClaim(String organizationId, String domain) {

        var claimed = validated(domain);
        var existing = repository.findByOrganizationIdAndDomain(organizationId, claimed);
        if (existing.isPresent()) {
            return toModel(existing.get());
        }
        requireRoomForOneMore(organizationId);
        return toModel(repository.save(EmailDomainClaimRecord.builder().organizationId(organizationId).domain(claimed)
                .token(newToken()).build()));
    }

    /**
     * Reads the claim's TXT record and stamps the claim as proved when it is there. Returns whether the domain is now
     * verified; a missing or stale record is an ordinary "not yet", not an error, because publishing DNS takes as long
     * as it takes.
     *
     * <p>
     * Deliberately not {@code @Transactional}: the resolver call in the middle of it is network I/O against a name the
     * caller chose. See {@link EmailDomainProof}.
     */
    public boolean verify(String organizationId, String domain) {

        var claimed = validated(domain);
        var claim = repository.findByOrganizationIdAndDomain(organizationId, claimed)
                .orElseThrow(() -> new NotFoundException("No email domain claim for " + claimed));
        if (!txtRecords.txtRecordsOf(RECORD_NAME_PREFIX + claimed).contains(RECORD_VALUE_PREFIX + claim.getToken())) {
            return false;
        }
        return proof.stamp(organizationId, claimed, claim.getToken());
    }

    /**
     * Proves a claimed domain through the directory that issued it. The claim must already exist, so an administrator
     * adds the domain first and proves it second, exactly as with DNS.
     *
     * <p>
     * Not {@code @Transactional}, for {@link #verify}'s reason: {@link DirectoryDomainProof} asks Microsoft about a
     * name the caller chose before it writes anything.
     */
    public boolean verifyViaDirectory(String organizationId, String domain) {

        return directoryProof.prove(organizationId, validated(domain));
    }

    /** Drops the claim and frees the domain, so another Organization can prove it. */
    @Transactional
    public void revoke(String organizationId, String domain) {

        var withdrawn = validated(domain);
        release.lock(organizationId);
        repository.deleteByOrganizationIdAndDomain(organizationId, withdrawn);
        release.free(organizationId, List.of(withdrawn));
    }

    /**
     * Un-verifies and frees every domain {@code ssoConnectionId} vouched for, leaving the claims on file so an
     * administrator can prove them again by whichever route is still open to them.
     *
     * <p>
     * Called wherever a connection's tenant stamp stops standing. {@link EntraTenantProof#provedAtAfter} clears it on
     * every repoint, and deleting the connection removes it just as surely, so both paths revoke here. A directory
     * proof rests on that stamp and on nothing else: a proof that outlived it would let an administrator prove a domain
     * against their own directory and then spend it against somebody else's, which is the laundering the stamp's own
     * expiry exists to refuse. A DNS-proved domain is untouched, and not by a filter here - {@link EmailDomainProof}
     * records no voucher on that path at all, because its record is still in the zone and nothing about the connection
     * bears on it.
     *
     * <p>
     * <strong>{@code vouched_by_connection_id} deliberately carries no foreign key, because no {@code ON DELETE} action
     * expresses this rule.</strong> {@code SET NULL} would leave the domain verified with no voucher at all, which is
     * precisely the laundering; {@code CASCADE} would destroy the Organization's claim on the domain outright - token,
     * published record and all - as a side effect of deleting a connection, when what the delete costs is the proof and
     * never the claim. The containment is application logic, and this method is it.
     */
    @Transactional
    public void revokeVouchedBy(String organizationId, Long ssoConnectionId) {

        release.lock(organizationId);
        var vouched = repository.findByOrganizationIdAndVouchedByConnectionId(organizationId, ssoConnectionId);
        if (vouched.isEmpty()) {
            return;
        }
        repository.saveAll(vouched.stream()
                .map(claim -> claim.toBuilder().verifiedAt(null).proofMethod(null).vouchedByConnectionId(null).build())
                .toList());
        release.free(organizationId, vouched.stream().map(EmailDomainClaimRecord::getDomain).toList());
    }

    /**
     * The comparable form of a domain: trimmed and lower-cased, with no judgement about whether it is well formed.
     * {@link dev.axonia.broker.application.SsoConnectionService} intersects what an administrator typed on a connection
     * with what this Organization has proved, and a connection saved before this table existed may carry anything at
     * all - so that intersection has to be able to compare a malformed domain rather than reject it.
     */
    public static String normalised(String domain) {

        return domain.trim().toLowerCase(Locale.ROOT);
    }

    private void requireRoomForOneMore(String organizationId) {

        if (repository.countByOrganizationId(organizationId) >= MAX_CLAIMS_PER_ORGANIZATION) {
            throw new ConflictException("TOO_MANY_EMAIL_DOMAIN_CLAIMS",
                    "An Organization may claim at most " + MAX_CLAIMS_PER_ORGANIZATION
                            + " email domains. Remove one that is no longer needed before claiming another.");
        }
    }

    /**
     * Whether {@code domain} has the shape every claim this class mints is held to: at most {@value #MAX_DOMAIN_LENGTH}
     * characters, and two or more well-formed DNS labels.
     *
     * <p>
     * Public because it is the precondition {@link SsoAliases#forDomain} needs and cannot check for itself. Deriving an
     * alias from a domain escapes dots and hyphens into one another, which only stays injective while a hyphen can
     * never sit next to a dot and two dots can never run together - so {@code ab-.cd.com} and {@code ab.-cd.com} would
     * derive one and the same alias. Nothing in {@link #normalised} rules that out, deliberately, and a connection
     * saved before this table existed may carry anything at all.
     */
    public static boolean isWellFormed(String domain) {

        return domain.length() <= MAX_DOMAIN_LENGTH && isDomain(domain);
    }

    private static String validated(String domain) {

        var claimed = normalised(domain);
        if (!isWellFormed(claimed)) {
            throw new ValidationException("INVALID_EMAIL_DOMAIN",
                    "'" + domain + "' is not an email domain, such as acme.example.");
        }
        return claimed;
    }

    /** At least two labels, each of them well formed. A single label is a host name, never an email domain. */
    private static boolean isDomain(String domain) {

        var labels = domain.split("\\.", -1);
        return labels.length >= 2 && Arrays.stream(labels).allMatch(EmailDomainClaims::isLabel);
    }

    private static boolean isLabel(String label) {

        return LABEL.matcher(label).matches() && !label.startsWith("-") && !label.endsWith("-");
    }

    private static String newToken() {

        var bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static EmailDomainClaim toModel(EmailDomainClaimRecord entity) {

        return new EmailDomainClaim(entity.getDomain(), RECORD_NAME_PREFIX + entity.getDomain(),
                RECORD_VALUE_PREFIX + entity.getToken(), entity.getVerifiedAt(), entity.getProofMethod());
    }
}

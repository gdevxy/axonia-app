package dev.axonia.broker.application;

import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.MicrosoftTenantDirectory;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import lombok.RequiredArgsConstructor;

/**
 * Ownership of a domain, proved by the directory that issued it rather than by a record in its DNS zone.
 *
 * <p>
 * The rule has two halves and needs both. Microsoft must say the domain belongs to directory T, and this Organization
 * must hold a connection that has <em>proved</em> T by a real sign-in. Either alone is unsound, and not symmetrically
 * so: Microsoft's answer alone is a squat vector, because a directory id is published in the discovery document any
 * caller can fetch, and {@link EmailDomainClaims} exists precisely to stop one Organization routing another's domain.
 * The stamp alone says nothing about the domain.
 *
 * <p>
 * <strong>The pair is weaker than the DNS check beside it, not stronger, and that is exactly why it is confined to
 * {@code *.onmicrosoft.com}.</strong> A TXT proof needs control of the domain's zone, an administrative capability a
 * handful of people hold. A tenant stamp needs only that somebody could <em>authenticate</em> at the directory, which
 * every employee can and many B2B guests can. So an ordinary Contoso employee could point a connection of their own
 * personal axonia Organization at Contoso's tenant through an app registration of their own, sign in as themselves to
 * earn {@code tenantProvedAt}, and - if this rule accepted custom domains - verify {@code contoso.com} there, locking
 * the real Contoso out of onboarding for precisely the reason {@link EmailDomainClaims} exists. Microsoft confirming
 * that it maps {@code contoso.com} to that directory does not close the gap: it confirms the directory, and the
 * attacker has already authenticated at the directory.
 *
 * <p>
 * {@link #MICROSOFT_ISSUED_SUFFIX} is what makes the weaker proof safe to accept at all. Microsoft operates the
 * {@code onmicrosoft.com} zone itself and delegates no part of a tenant's subdomain of it, so no administrator can ever
 * publish a TXT record anywhere under it: the DNS proof is not merely inconvenient there, it is impossible by
 * construction, which is the whole reason this second proof exists. The same argument admits a deeper name under a
 * tenant's own subdomain rather than leaving it to an omission - it is equally Microsoft's and equally unpublishable -
 * and Entra maps no such name to a directory in any case. Confining the rule to that zone leaves a residual risk of one
 * shape only: an insider claiming their own employer's {@code *.onmicrosoft.com} name, which nobody routes mail on.
 * Every real domain keeps DNS TXT as its sole proof.
 *
 * <p>
 * <strong>Widening this back out is the mistake to guard against.</strong> The two halves read as though they compose
 * into something strong, and they do not; nothing about a custom domain that Microsoft genuinely maps to the proved
 * directory makes it safe to accept. {@code DirectoryDomainProofTest} holds that case directly, in
 * {@code refusesACustomDomainMicrosoftGenuinelyMapsToTheProvedDirectory}, which goes red on any relaxation of the
 * suffix rule.
 *
 * <p>
 * Which connections may vouch is {@link EntraTenantProof#expectsATenantProof}'s rule and not restated here: Entra,
 * federated on Microsoft's own keys, which is every OIDC connection and a SAML one whose assertions Keycloak validates
 * against certificates it downloaded from the descriptor URL axonia derived. A SAML connection on a pasted certificate
 * carries a stamp that means nothing, and {@code graphReadsAllowed} refuses it on the same rule.
 *
 * <p>
 * Separate from {@link EmailDomainClaims} for the reason {@link EmailDomainProof} is: the lookup is an outbound call
 * against a name the claimant chose, and holding a pooled connection across it is how a handful of concurrent requests
 * park the pool for every tenant.
 *
 * <p>
 * The write itself belongs to {@link EmailDomainProof} rather than to a method here, and for a reason stronger than
 * tidiness. A {@code @Transactional} method invoked on {@code this} never passes through Spring's proxy, so a private
 * or same-class write would carry an annotation that could not fire - the trap {@link EmailDomainProof}'s own javadoc
 * describes, which an earlier revision of this class walked straight into. Delegating puts the write behind a bean
 * boundary, where its transaction is real, and it keeps one place deciding what a stamp may overwrite.
 */
@Component
@RequiredArgsConstructor
public class DirectoryDomainProof {

    /**
     * The zone Microsoft operates itself, with its leading dot, so the test is a label boundary rather than a string
     * ending. A bare {@code endsWith("onmicrosoft.com")} would accept {@code evilonmicrosoft.com}, a name an attacker
     * registers in seconds, and the length test below rules out the apex {@code onmicrosoft.com} itself, which belongs
     * to no tenant and would route every Microsoft customer's initial name at one Organization.
     */
    private static final String MICROSOFT_ISSUED_SUFFIX = ".onmicrosoft.com";

    private final SsoConnectionStore connections;
    private final MicrosoftTenantDirectory directory;
    private final EmailDomainProof proof;

    /**
     * Proves {@code domain} for {@code organizationId} when a proved directory vouches for it, and answers whether the
     * domain is verified afterwards. A domain Microsoft does not place in a proved directory is an ordinary "not yet",
     * never an error: an administrator who has not yet run the sign-in test is in a normal state, not a broken one. So
     * is a real domain, which this proof never accepts however the directory answers - see the class javadoc.
     *
     * <p>
     * The suffix test comes before the lookup rather than after it, for three reasons in ascending order of weight. It
     * saves a round trip on a name this method will refuse whatever comes back; it does not tell Microsoft about a
     * domain axonia will not act on, which for a custom domain is somebody's private business; and it keeps the refusal
     * of every real domain independent of Microsoft's answer, so no reply, and no compromise of the lookup, can be the
     * thing that decides. It also stops an administrator turning a claim into an unbounded supply of outbound fetches
     * against arbitrary names, which is the abuse bound {@code EmailDomainClaims.MAX_CLAIMS_PER_ORGANIZATION} exists
     * for on the DNS side.
     */
    public boolean prove(String organizationId, String domain) {

        var claimed = domain.strip().toLowerCase(Locale.ROOT);
        if (!isMicrosoftIssuedName(claimed)) {
            return false;
        }
        var vouched = directory.tenantOf(claimed);
        if (vouched.isEmpty()) {
            return false;
        }
        return voucherFor(organizationId, vouched.get(), claimed)
                .map(voucher -> proof.stampVouched(organizationId, claimed, voucher.getId())).orElse(false);
    }

    /**
     * A connection of this Organization that has proved exactly the directory Microsoft named, and first the one that
     * declares the domain, because the proof covers no other. Read outside the write's transaction; the write re-reads
     * the claim for the reason {@link EmailDomainProof} re-reads it.
     */
    private Optional<SsoConnectionRecord> voucherFor(String organizationId, String tenant, String domain) {

        return connections.findByOrganizationIdAndTenantProvedAtNotNull(organizationId).stream()
                .filter(EntraTenantProof::expectsATenantProof)
                .filter(c -> EntraTenantProof.namesTheSameTenant(c.getAadTenantId(), tenant))
                .min(Comparator.comparing(c -> !declares(c, domain)));
    }

    private static boolean declares(SsoConnectionRecord connection, String domain) {

        return SsoConnectionService.emailDomainsOf(connection).stream().map(EmailDomainClaims::normalised)
                .anyMatch(domain::equals);
    }

    /**
     * Whether {@code domain} is a name Microsoft issued and still operates. The length test is what refuses the apex,
     * and matching on {@link #MICROSOFT_ISSUED_SUFFIX} with its leading dot is what refuses both
     * {@code evilonmicrosoft.com} and {@code onmicrosoft.com.attacker.example}. Called on the already-normalised form,
     * so a name typed in mixed case or padded with spaces is compared as the same name.
     */
    private static boolean isMicrosoftIssuedName(String domain) {

        return domain.length() > MICROSOFT_ISSUED_SUFFIX.length() && domain.endsWith(MICROSOFT_ISSUED_SUFFIX);
    }
}

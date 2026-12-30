package dev.axonia.broker.application;

import java.time.Clock;

import org.springframework.stereotype.Component;

import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.GraphConsentProbe;

/**
 * Attaches admin-consent state to an SSO connection: re-reading the verdict for its Entra tenant, and composing the URL
 * an administrator uses to grant it.
 *
 * <p>
 * Pulled out of {@code SsoConnectionService} rather than left as private methods there: both pieces read the same
 * collaborator ({@link GraphConsentProbe}), apply only to an ENTRA connection, and keeping them here is what keeps the
 * connection lifecycle class itself within this project's cyclomatic-complexity budget.
 */
@Component
public class EntraConsentAssembler {

    /**
     * What an administrator is told while the tenant claim is still only their own assertion. Names the missing step
     * rather than the refusal, because signing in through the connection is both the proof and the thing they were
     * going to do next anyway.
     */
    static final String UNPROVED_TENANT_DETAIL = "consent is not read until somebody from this Microsoft directory has "
            + "signed in through this connection";

    /**
     * The same state on a SAML connection, where signing in would <em>not</em> resolve it: Keycloak validates a SAML
     * assertion against a certificate the administrator supplied, so nothing arriving over it can establish who owns
     * the directory - see {@link EntraTenantProof}. Telling a SAML administrator to sign in would send them to do
     * something that can never work, so this says what is actually true instead.
     */
    static final String SAML_TENANT_DETAIL = "consent is not read for a SAML connection: proving which Microsoft "
            + "directory it belongs to needs OIDC. Sign-in, group membership and profile import are unaffected";

    private final GraphConsentProbe consentProbe;
    private final EntraTenantProof tenantProof;
    private final Clock clock;

    EntraConsentAssembler(GraphConsentProbe consentProbe, EntraTenantProof tenantProof, Clock clock) {
        this.consentProbe = consentProbe;
        this.tenantProof = tenantProof;
        this.clock = clock;
    }

    /**
     * Re-reads consent for {@code entity}'s Entra tenant and stamps the verdict onto it. A non-ENTRA entity is returned
     * unchanged: consent is a property of an Entra tenant, and a connection with none has nothing to check.
     *
     * <p>
     * A tenant whose ownership is unproved is not probed at all. The probe mints a client-credentials token against
     * that tenant's own Microsoft endpoint, so running it would both reach out to a directory nobody has shown this
     * Organization has any claim on and report back whether that directory has consented - which is precisely the fact
     * somebody claiming a directory that is not theirs would need. {@link EntraTenantProof} decides; the verdict
     * becomes {@link GraphConsent#UNKNOWN} with a detail naming the missing step.
     *
     * <p>
     * Consent is a diagnostic, never a gate: it is read as a side effect of create/update/verify, all of which must
     * still succeed - without orphaning a broker connection - even when the read itself fails.
     * {@link GraphConsentProbe} already degrades the Graph failures it recognises (outages, missing or incomplete
     * consent) to a {@link GraphConsent} value, but the token endpoint returning 200 with no {@code access_token} - a
     * captive portal, a misbehaving corporate proxy, an Entra anomaly - throws a bare {@code IllegalStateException}
     * that nothing between here and the caller catches. Catching {@code RuntimeException} broadly in
     * {@link #checkedVerdict} is deliberate, not lazy: it is the one place standing between an unrelated infrastructure
     * hiccup and a request that fails after the broker call already succeeded, leaving an orphaned Keycloak IdP behind.
     */
    public SsoConnectionRecord withConsent(SsoConnectionRecord entity) {

        if (!entity.getProvider().federatesMicrosoftDirectory()) {
            return entity;
        }
        var verdict = tenantProof.graphReadsAllowed(entity)
                ? checkedVerdict(entity.getAadTenantId())
                : new GraphConsentProbe.ConsentVerdict(GraphConsent.UNKNOWN, unprovedDetailFor(entity));
        return entity.toBuilder().graphConsent(verdict.status()).graphConsentDetail(verdict.detail())
                .graphConsentCheckedAt(clock.instant()).build();
    }

    /**
     * Why the tenant is unproved, in terms of what the administrator can do about it. The two protocols are genuinely
     * different situations rather than one situation phrased twice: OIDC is waiting for a sign-in, SAML is waiting for
     * nothing.
     */
    private static String unprovedDetailFor(SsoConnectionRecord entity) {

        return entity.getProtocol() == SsoProtocol.SAML ? SAML_TENANT_DETAIL : UNPROVED_TENANT_DETAIL;
    }

    private GraphConsentProbe.ConsentVerdict checkedVerdict(String aadTenantId) {

        try {
            return consentProbe.check(aadTenantId);
        } catch (RuntimeException ex) {
            return new GraphConsentProbe.ConsentVerdict(GraphConsent.UNKNOWN, ex.getMessage());
        }
    }

    /** The Entra admin-consent URL for {@code entity}'s tenant, or null when there is none to compose. */
    public String consentUrlOf(SsoConnectionRecord entity) {

        var provider = entity.getProvider();
        if (!provider.federatesMicrosoftDirectory() || entity.getAadTenantId() == null) {
            return null;
        }
        return consentProbe.consentUrlFor(entity.getAadTenantId());
    }
}

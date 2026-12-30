package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.EntraFederationMetadataUrl;
import dev.axonia.broker.domain.EntraTenantBinding;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import lombok.RequiredArgsConstructor;

/**
 * Proof that the Organization holding an Entra connection also holds the Microsoft directory that connection names.
 *
 * <p>
 * {@link EntraTenantGuard} constrains what an administrator may <em>type</em>: {@code aadTenantId} must equal the first
 * path segment of the connection's login target, and that login target must sit on a Microsoft identity host. Both of
 * those values arrive in the same request body from the same person, so together they establish self-consistency and
 * nothing more. Nothing in them shows the Organization has anything to do with the directory being named, and axonia's
 * Azure app registration is multi-tenant: the Graph client credential identifies axonia, so any tenant that has granted
 * admin consent will mint a token for whoever asks. An administrator holding {@code sso:write} in one Organization
 * could therefore name a competitor's tenant and have that competitor's group directory rendered in their own
 * role-binding UI.
 *
 * <p>
 * The missing fact is the one an administrator cannot assert: that <em>Microsoft</em> authenticated somebody at that
 * tenant, and that they arrived through this connection. axonia sees the result as two claims on its own access token:
 * {@code identity_provider}, the alias the caller signed in through, and {@code entra_tid}, the directory id the
 * upstream Entra token or assertion carried, imported by the {@code entra-tid-importer} broker mapper. Neither is the
 * caller's to choose.
 *
 * <p>
 * <strong>Which keys the tenant id rode on.</strong> The two protocols differ in who signs the assertion the
 * {@code tid} rides on, and over SAML that answer is no longer a single one:
 *
 * <ul>
 * <li><strong>OIDC.</strong> {@code SsoProviderConfig.OidcConfig} has no field for a JWKS or token endpoint, so the
 * administrator cannot supply signing keys at all. They are read out of the discovery document published at the issuer
 * and handed to Keycloak by {@link SsoProviderConfigMapper}, which does <em>not</em> discover them for itself - an
 * earlier version of this paragraph said it did, and that belief is what shipped every OIDC connection without an
 * authorization endpoint. {@link EntraTenantGuard} has already pinned that issuer to {@code login.microsoftonline.com}
 * or {@code sts.windows.net} with {@code aadTenantId} as its first path segment, so the document is fetched from that
 * tenant's own Microsoft endpoint, the keys are the ones it names, and the {@code tid} is Microsoft's word.</li>
 * <li><strong>SAML.</strong> Two trust roots, recorded on the row as {@link SamlTrustRoot} by the save that handed
 * Keycloak the configuration. On {@code DESCRIPTOR_URL}, {@code SsoProviderConfigMapper.validatingKeysOf} handed
 * Keycloak {@code metadataDescriptorUrl} and no {@code signingCertificate}, and {@link EntraFederationMetadataUrl}
 * derived that address from {@code aadTenantId} and the application id rather than accepting one from the request body,
 * so Keycloak validates against certificates it downloaded from Microsoft itself - the same footing as the discovery
 * document above, and the {@code tenantid} Entra puts on every assertion is Microsoft's word. On
 * {@code PASTED_CERTIFICATE}, {@code signingCertificate} came out of the customer's metadata XML, which is unsigned and
 * pasted by the same administrator, and an attacker who pastes metadata naming the victim's {@code sts.windows.net}
 * entity id alongside a certificate they generated can sign an assertion carrying any {@code tenantid} they like. On
 * that root the proof would be another self-assertion, wearing the shape of one that is not, so it is refused. A row
 * with no recorded root - one written before the column existed - is refused too: {@code metadata_confirmed_at} cannot
 * stand in, because the sweep moves it without touching Keycloak.</li>
 * </ul>
 *
 * <p>
 * The importer is provisioned on every Entra SAML connection regardless of root ({@code KeycloakBrokerMappers}), and
 * the gate lives here alone: reconciliation never removes a mapper, so a connection that fell back to a pasted
 * certificate would keep the importer anyway, and a rule that depended on which mappers happen to be installed is one
 * an operator can defeat in the Keycloak console. An attribute that is imported and then ignored costs nothing.
 *
 * <p>
 * <strong>This proof rests on {@link EntraTenantGuard#validatedTenantForCreate} and
 * {@link EntraTenantGuard#validatedTenantForUpdate} continuing to pin the issuer's host.</strong> The {@code tid}
 * comparison does not stand on its own: with the Microsoft-host allowlist relaxed, an administrator points
 * {@code issuer} at an OpenID provider they run, which emits whatever {@code tid} they ask it to, and the comparison
 * below then confirms the administrator against themselves. Those two guard methods are load-bearing for tenant
 * ownership and not merely for configuration hygiene.
 *
 * <p>
 * The stamp is deliberately not permanent: {@link #provedAtAfter} clears it whenever a connection is repointed at a
 * different tenant, so proving ownership of one directory can never be spent on reading another.
 *
 * <p>
 * Separate from {@link EntraTenantGuard} for the same reason {@link EmailDomainProof} is separate from
 * {@link EmailDomainClaims}: the guard validates a request body and touches no state, while this records a runtime fact
 * and writes. Folding the two together would also have pushed the guard past this project's per-class complexity
 * budget.
 */
@Component
@RequiredArgsConstructor
public class EntraTenantProof {

    private final SsoConnectionStore repository;
    private final SsoConnectionDomainStore domainRepository;
    private final Clock clock;

    /**
     * Whether Microsoft Graph may be read for {@code connection}. Every Graph call site asks this first and returns
     * nothing rather than calling out, so an unproved tenant costs an empty answer instead of somebody else's
     * directory.
     *
     * <p>
     * {@link #expectsATenantProof} is re-checked here rather than trusted from {@link #isProvedBy}, so the refusal
     * holds on the read path and not only on the write: a SAML row that fell back to a pasted certificate after it was
     * stamped, or one whose provider or protocol changed since, reads no directory regardless of what it was proved
     * against at write time.
     */
    @Transactional(readOnly = true)
    public boolean graphReadsAllowed(SsoConnectionRecord connection) {

        return connection.getTenantProvedAt() != null && expectsATenantProof(connection);
    }

    /**
     * Records that {@code tid} signed in through {@code alias}, when that is a proof and not merely a sign-in.
     *
     * <p>
     * Called from the just-in-time provisioning path, so it runs on the first request of every sign-in window and must
     * stay cheap: a caller carrying no Entra tenant claim never reaches the database at all, and a connection already
     * proved is never written again.
     *
     * <p>
     * Everything that does not prove anything is silently ignored rather than refused. This is not a request the caller
     * made - they asked for some unrelated page - so there is no failure to report to them, and a sign-in through a
     * connection that is not Entra, or one whose stored tenant disagrees with the token, is an ordinary state rather
     * than an incident. The write itself carries the same rule: see {@link SsoConnectionStore#stampTenantProvedAt},
     * which cannot fail a page load however many members of one Organization sign in at once.
     *
     * <p>
     * {@code alias} is whichever alias the member actually signed in through, which need not be the connection's base
     * alias - a second or later domain's alias lives only in {@code sso_connection_domain}. See {@link #connectionFor}
     * for how that is resolved.
     */
    @Transactional
    public void recordProofFromSignIn(String organizationId, String alias, String tid) {

        if (organizationId == null || alias == null || alias.isBlank() || tid == null || tid.isBlank()) {
            return;
        }
        connectionFor(organizationId, alias).filter(c -> isProvedBy(c, tid))
                .ifPresent(c -> repository.stampTenantProvedAt(organizationId, c.getId(), clock.instant()));
    }

    /**
     * The connection a member signing in through {@code alias} arrived on. The base alias is tried second rather than
     * dropped, because a DRAFT connection and one whose domains are all currently unproved still route on it alone and
     * carry no {@code sso_connection_domain} row at all.
     *
     * <p>
     * Public because {@link ConnectionTestVerdict} asks the same question of the same claim: a sign-in test passes only
     * when the token's {@code identity_provider} names the connection under test, and "which connection is this alias?"
     * is one rule. Two implementations of it would drift, and both callers decide what a proof is worth - this one
     * whether Graph may be read, that one whether {@code tenantProvedAt} is stamped at all.
     */
    @Transactional(readOnly = true)
    public Optional<SsoConnectionRecord> connectionFor(String organizationId, String alias) {

        return domainRepository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias)
                .flatMap(route -> repository.findByOrganizationIdAndId(organizationId, route.getSsoConnectionId()))
                .or(() -> repository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias));
    }

    /**
     * The proof an updated connection keeps: cleared when the write repoints the connection at another tenant, and
     * cleared when the write puts a SAML row on {@code PASTED_CERTIFICATE} - the one trust root a proof cannot rest on.
     * A connection proved against the Organization's own directory and then repointed at somebody else's would
     * otherwise carry its proof across, which is the whole exploit again with one extra step.
     *
     * <p>
     * A null {@code newTrustRoot} - the SAML-draft save, which hands Keycloak nothing at all, or any OIDC save, for
     * which {@code SsoProviderConfigMapper.trustRootOf} always answers null - carries no root of its own and so cannot
     * have moved the connection onto a pasted certificate; it leaves the stamp exactly as stored. For a SAML draft that
     * stamp is left for the later ENABLED save that actually reaches Keycloak to judge, and {@link #graphReadsAllowed}
     * refuses it in the meantime because {@link #expectsATenantProof} still reads the stored root rather than this
     * write's; for OIDC the stamp is simply correct, since {@link #restsOnMicrosoftsKeys} never asks OIDC for a root at
     * all.
     *
     * <p>
     * Static because it is a pure function of the row and the values replacing it, in the same spirit as
     * {@link EntraTenantBinding}. That keeps {@code SsoConnectionService} from taking a collaborator it would only ever
     * ask this one stateless question of.
     */
    public static Instant provedAtAfter(SsoConnectionRecord stored, String newAadTenantId, SamlTrustRoot newTrustRoot) {

        return namesTheSameTenant(stored.getAadTenantId(), newAadTenantId)
                && !putsASamlRowOnAPastedCertificate(stored.getProtocol(), newTrustRoot)
                        ? stored.getTenantProvedAt()
                        : null;
    }

    /**
     * Whether this write is the one that puts a SAML row on the trust root a proof cannot rest on. Asked only of the
     * root a write is putting the connection on, never the one it is already stored with -
     * {@link #restsOnMicrosoftsKeys} answers that question, for the read path and for a fresh sign-in.
     */
    private static boolean putsASamlRowOnAPastedCertificate(SsoProtocol protocol, SamlTrustRoot newTrustRoot) {

        return protocol == SsoProtocol.SAML && newTrustRoot == SamlTrustRoot.PASTED_CERTIFICATE;
    }

    /**
     * A sign-in proves the tenant when the connection federates Entra on Microsoft's keys
     * ({@link #expectsATenantProof}), names a tenant, and that tenant is the one on the assertion. The
     * {@link #expectsATenantProof} test is what makes the rule hold for a row whose {@code tenantid} arrived some other
     * way - a mapper added by hand in the Keycloak console, a row that fell back to a pasted certificate - independent
     * of which mappers happen to be installed. Which SAML roots a {@code tenantid} counts on is in the class javadoc.
     *
     * <p>
     * An already-proved connection answers false so the stamp is written once and the provisioning path stays a read.
     */
    private static boolean isProvedBy(SsoConnectionRecord connection, String tid) {

        return connection.getTenantProvedAt() == null && expectsATenantProof(connection)
                && namesTheSameTenant(connection.getAadTenantId(), tid);
    }

    /**
     * Whether a sign-in through this connection is supposed to prove a directory at all: Entra, federated on
     * Microsoft's own keys. Every other connection proves nothing by signing anybody in, and a null
     * {@code tenantProvedAt} on one is the ordinary state rather than a fault.
     *
     * <p>
     * Public because {@link ConnectionTestVerdict} needs the same rule to tell a sign-in test that proved nothing
     * because there was nothing to prove from one that proved nothing because the {@code entra-tid-importer} is not
     * actually provisioned on the identity provider. Extracted from {@link #isProvedBy} rather than copied, so the two
     * questions - "should this have proved a tenant?" and "did it?" - can never answer over different populations.
     *
     * <p>
     * True whatever {@code aadTenantId} holds, blank included. A connection expected to prove a directory it does not
     * name is half configured rather than exempt, and answering false for it would report a sign-in test as PASSED with
     * no stamp behind it - the misleading green this check exists to remove. {@link #namesADirectory} is what tells the
     * two apart, for a caller that has to say which one it found.
     */
    public static boolean expectsATenantProof(SsoConnectionRecord connection) {

        return connection.getProvider().federatesMicrosoftDirectory()
                && restsOnMicrosoftsKeys(connection.getProtocol(), connection.getSamlTrustRoot());
    }

    /**
     * Whether the keys an assertion is validated against are Microsoft's. OIDC keys come from the discovery document at
     * an issuer {@link EntraTenantGuard} pinned to a Microsoft host, always. SAML keys are Microsoft's only when
     * Keycloak downloaded them from the descriptor URL axonia derived; a pasted certificate is the administrator's, and
     * an unrecorded root is refused rather than guessed.
     */
    private static boolean restsOnMicrosoftsKeys(SsoProtocol protocol, SamlTrustRoot trustRoot) {

        return switch (protocol) {
            case OIDC -> true;
            case SAML -> trustRoot == SamlTrustRoot.DESCRIPTOR_URL;
        };
    }

    /**
     * Whether the column names a Microsoft directory at all. A blank names nothing, so nothing can ever agree with it:
     * every comparison below is false against it, and a connection in that state can never be stamped.
     *
     * <p>
     * Public and separate so {@link ConnectionTestVerdict} can diagnose that state rather than only suffer it, and
     * without a second spelling of what a blank tenant means one package apart.
     */
    public static boolean namesADirectory(String aadTenantId) {

        return aadTenantId != null && !aadTenantId.isBlank();
    }

    /**
     * Entra renders a directory id in either case, so the comparison is case-insensitive; a blank names nothing.
     *
     * <p>
     * Public because {@link DirectoryDomainProof} asks the same question of the same column and had a verbatim copy of
     * this method. "Is this the same directory?" is one rule, and two implementations of it one package apart would
     * drift - which is a security question here, not a style one: both callers decide what a stamp is worth.
     */
    public static boolean namesTheSameTenant(String one, String other) {

        return namesADirectory(one) && other != null && one.strip().equalsIgnoreCase(other.strip());
    }
}

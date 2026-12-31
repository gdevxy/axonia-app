package dev.axonia.broker.adapter.out.identity;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.application.SuccessionRecorder;
import dev.axonia.broker.application.WorkforceMemberships;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.spi.SignInObserver;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * What the broker writes down about a sign-in, told by just-in-time provisioning once per window.
 *
 * <p>
 * Before the profile upsert, {@link SuccessionRecorder} is offered the sign-in. It runs <em>before</em> rather than
 * after because the upsert rewrites {@code identity_user.email} to the address the member has just arrived with and the
 * record's whole question is how that address relates to the one they held.
 *
 * <p>
 * After it, an Entra connection earns the right to have its directory read. A brokered sign-in is the only moment
 * axonia learns something about the customer's Microsoft tenant that the administrator who typed it did not choose, so
 * {@link EntraTenantProof} is offered the two claims that carry it.
 *
 * <p>
 * On every sign-in, the caller's {@link PlatformAccounts} account is settled. A person who owns their account, by the
 * ways in that {@link AccountOwnership} reads, has it recorded wherever they sign in. Without it, somebody who joined
 * nothing would be recorded nowhere axonia can see. For an account with no way in of the person's own, the memberships
 * decide: an enterprise's workforce has none, because their data is the enterprise's and leaves with it. So a sign-in
 * into a Community Hub records the account, and one into an enterprise erases a stray one when the person holds no
 * active hub membership. A token that names no Organization is decided by the memberships the identity provider holds,
 * read through {@link WorkforceMemberships}: recorded unless every membership is an enterprise's. Ownership is read
 * only where it can change that outcome. A failed read neither records nor erases. It is told after the profile is
 * provisioned, so a first sign-in already counts the membership it has just written. An unknown Organization, which
 * {@code OrganizationLifecycleFilter} has already refused, settles nothing.
 *
 * <p>
 * The succession record and the account are the two whose failure is caught rather than raised: nothing the caller
 * asked for depends on either. See {@link #beforeProvisioning} for the record's reasons.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BrokerSignIns implements SignInObserver {

    /** The alias the caller signed in through, emitted by the {@code identity-provider} client protocol mapper. */
    private static final String IDENTITY_PROVIDER_CLAIM = "identity_provider";

    /**
     * The upstream Entra {@code tid}, imported by the {@code entra-tid-importer} broker mapper and emitted by the
     * {@code entra-tid} client protocol mapper. Package-private so {@code RealmUserProfileTest} can pin the realm files
     * to the name actually read here rather than to a retyped copy of it.
     */
    public static final String ENTRA_TID_CLAIM = "entra_tid";

    private final SuccessionRecorder successionRecorder;
    private final EntraTenantProof entraTenantProof;
    private final PlatformAccounts platformAccounts;
    private final OrganizationRegistry registry;
    private final WorkforceMemberships memberships;
    private final AccountOwnership ownership;

    /**
     * The one thing before the upsert that can fail without the request being wrong, so it is caught.
     *
     * <p>
     * Two failures are real here and neither is the member's fault. The record is the only step that calls out to the
     * Keycloak admin API, and a broker that is down or slow would otherwise turn an ordinary page load into a 500 for
     * every member of a migrating customer. And the provisioning window debounces without coordinating: a single-page
     * app fires several API calls at once, all of them pass it together, and all of them attempt the insert -
     * {@code uq_sso_succession_link} then refuses every one but the first. Both neighbours are already safe to run
     * twice ({@code provision} is an upsert, {@code stampTenantProvedAt} a targeted update); this is the only write
     * that is not, so the duplicate key is caught rather than designed away.
     *
     * <p>
     * <strong>Caught here rather than inside {@link SuccessionRecorder#recordFromSignIn}.</strong> That method is
     * {@code @Transactional}, so a catch within it would leave the transaction marked rollback-only and surface as an
     * {@code UnexpectedRollbackException} at commit - the same 500 with a more confusing message. Outside the proxy the
     * transaction has already rolled back cleanly, and {@code provision} opens its own.
     *
     * <p>
     * <strong>The retry is the next window, not the next request.</strong> Nothing is lost by waiting. A member the
     * record has not caught keeps their account either way - the succession joined the arrival to it inside Keycloak,
     * and that is what actually signs them in. The record is how an administrator sees and reverses a match, not how
     * the match works.
     */
    @Override
    public void beforeProvisioning(IdentityClaims claims) {

        try {
            successionRecorder.recordFromSignIn(claims.organizationId(), CurrentToken.claim(IDENTITY_PROVIDER_CLAIM),
                    claims.userId(), claims.email());
        } catch (RuntimeException failure) {
            // An operator reading this has to know whether to act or to wait, so it says which: the sign-in worked,
            // and the record is retried after the debounce window rather than on the member's next request.
            log.warn(
                    "Could not record whether a connection succession matched {} in organization {}; their sign-in "
                            + "succeeded and is unaffected, and the record is retried on their next request after {}, "
                            + "not before. A duplicate key here is the benign race between one page load's parallel "
                            + "requests and means the record was already written",
                    claims.userId(), claims.organizationId(), RESEEN_AFTER, failure);
        }
    }

    @Override
    public void afterProvisioning(IdentityClaims claims) {

        entraTenantProof.recordProofFromSignIn(claims.organizationId(), CurrentToken.claim(IDENTITY_PROVIDER_CLAIM),
                CurrentToken.claim(ENTRA_TID_CLAIM));
    }

    @Override
    public void signedIn(IdentityClaims claims) {

        try {
            settleAccount(claims);
        } catch (RuntimeException failure) {
            log.warn(
                    "Could not settle the platform account of {}; their sign-in succeeded and is unaffected, and the "
                            + "account is settled on their next request after {}, not before",
                    claims.userId(), RESEEN_AFTER, failure);
        }
    }

    private void settleAccount(IdentityClaims claims) {

        if (claims.organizationId() == null) {
            if (!memberships.isEnterpriseWorkforceOnly(claims.userId()) || ownership.ownedByPerson(claims.userId())) {
                platformAccounts.recordSignIn(claims);
            }
            return;
        }
        var kind = registry.organization(claims.organizationId()).map(Organization::kind);
        if (kind.filter(OrganizationKind.HUB::equals).isPresent()) {
            platformAccounts.recordSignIn(claims);
        } else if (kind.filter(OrganizationKind.ENTERPRISE::equals).isPresent()) {
            settleEnterpriseSignIn(claims);
        }
    }

    private void settleEnterpriseSignIn(IdentityClaims claims) {

        if (ownership.ownedByPerson(claims.userId())) {
            platformAccounts.recordSignIn(claims);
        } else {
            platformAccounts.eraseIfEnterpriseWorkforceOnly(claims.userId());
        }
    }
}

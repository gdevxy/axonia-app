package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.UserDirectory;
import lombok.RequiredArgsConstructor;

/**
 * Writes down each member a succession matched, at the one moment axonia can still tell.
 *
 * <p>
 * The matching itself happens inside Keycloak, in {@code SuccessionLinkAuthenticator}, which has no way to tell this
 * application what it decided. What it leaves behind is a state: the member holds a federated identity on an alias of
 * the arriving connection <em>and</em> one on an alias of the connection it succeeds. So the row records a state
 * <em>consistent with</em> a match rather than proof the succession caused it - Keycloak's own confirm-existing-account
 * flow can leave the same pair behind for a member who linked the two connections by hand. That is still far narrower
 * than the alternative, which would be to record everybody who merely arrived through a connection with an open window;
 * and the reversal exists precisely because a record can name somebody it should not have.
 *
 * <p>
 * <strong>It runs before {@code UserService.provision} and not after.</strong> The upsert rewrites
 * {@code identity_user.email} to the address the member has just arrived with, and comparing the two addresses is the
 * whole of how the record knows whether the succession matched them exactly or through the declared rewrite. One
 * statement later both addresses are the same one, and the address they were actually matched on is gone.
 *
 * <p>
 * It sits inside the just-in-time provisioning window for the reason {@link EntraTenantProof} does: a record written
 * once must not put a database read in front of every page load. The order of the refusals below is what keeps that
 * promise for the connections nobody declared a succession for, which is almost all of them - a sign-in through one
 * costs the alias lookup {@link EntraTenantProof} was going to make anyway, and stops there, with no admin-API round
 * trip and no read of {@code sso_succession_link}.
 *
 * <p>
 * Beside {@link SuccessionService} in {@code application}, because {@link DeclaredSuccession} - the one place a
 * succession may be resolved from a row - is package-private here on purpose, exactly as
 * {@code DeclaredSuccessionAddresses} is. Reading the window a second way is the duplication that lets the doors of
 * this feature drift apart.
 */
@Service
@RequiredArgsConstructor
public class SuccessionRecorder {

    private final SsoConnectionStore connections;
    private final ConnectionRouting routing;
    private final SuccessionLinkStore links;
    private final UserDirectory directory;

    /**
     * Asked one question and nothing else: which connection an alias belongs to. {@link EntraTenantProof#connectionFor}
     * is public precisely because that is one rule with several callers, and a base alias is not the only answer - a
     * connection's second and later domains each carry an alias of their own, recorded only on
     * {@code sso_connection_domain}.
     */
    private final EntraTenantProof aliasOwner;

    private final MemberIdentityLinks memberIdentityLinks;
    private final Clock clock;
    private final UnmatchedArrivals unmatched;

    /**
     * Records that this arrival was a returning member, when it was one.
     *
     * <p>
     * Everything that is not a match is silently ignored rather than refused, for the reason
     * {@link EntraTenantProof#recordProofFromSignIn} states about its own path: this is not a request the caller made,
     * so there is no failure to report to them, and arriving under no succession is the ordinary case rather than an
     * incident.
     *
     * @param organizationId
     *            the Organization the token is scoped to
     * @param alias
     *            whichever alias the member signed in through, which need not be the connection's base alias
     * @param subject
     *            the member's Keycloak subject, which a succession match deliberately leaves unchanged: the arrival was
     *            joined to the account, so the account's identity is the one that survives
     * @param arrivingAddress
     *            the address the upstream asserted on this sign-in
     */
    @Transactional
    public void recordFromSignIn(String organizationId, String alias, String subject, String arrivingAddress) {

        if (incomplete(organizationId, alias, subject, arrivingAddress)) {
            return;
        }
        var arriving = aliasOwner.connectionFor(organizationId, alias).orElse(null);
        if (arriving == null) {
            return;
        }
        var now = Instant.now(clock);
        var succession = DeclaredSuccession.on(arriving, organizationId, connections);
        // Cheapest refusal as early as it can go, with one deliberate exception. DeclaredSuccession.on short-circuits
        // on the row already in hand for every connection under no succession - almost all of them - and costs one
        // indexed read for the rest, so the free in-memory memo sits behind it rather than in front of it: there is
        // nothing worth remembering about a connection that has never had a window. sso_succession_link is asked only
        // past both, and the admin-API round trip only past all three.
        if (!succession.isOpenAt(now) || !unmatched.isDue(arriving, subject) || alreadyRecorded(arriving, subject)) {
            return;
        }
        if (wasMatched(subject, arriving, succession)) {
            save(arriving, subject, arrivingAddress, now);
        } else {
            unmatched.remember(arriving, subject);
        }
    }

    /**
     * A sign-in missing any of the four cannot have been matched by an address, and one missing the alias is every
     * sign-in that was not brokered at all - which is most of them on a hub.
     */
    private static boolean incomplete(String organizationId, String alias, String subject, String arrivingAddress) {

        return isBlank(organizationId) || isBlank(alias) || isBlank(subject) || isBlank(arrivingAddress);
    }

    /**
     * The state clause 2 leaves behind, read in one admin-API call. Both halves are required: a link on the predecessor
     * without one here is a member who has not arrived yet, and a link here without one on the predecessor is somebody
     * the succession had nothing to do with.
     *
     * <p>
     * Both alias sets come from {@link ConnectionRouting#everyAliasOf}, which is also the set
     * {@link SuccessionService#undo} clears. They are deliberately the same call rather than the same idea: a set read
     * here and a narrower one cleared there would leave a member linked with the record of it already deleted.
     */
    private boolean wasMatched(String subject, SsoConnectionRecord arriving, DeclaredSuccession succession) {

        var held = Set.copyOf(memberIdentityLinks.federatedIdentitiesOf(subject));
        return holdsOneOf(held, routing.everyAliasOf(arriving)) && holdsOneOf(held,
                routing.everyAliasOf(succession.predecessorConnectionId(), succession.predecessorBaseAlias()));
    }

    private static boolean holdsOneOf(Set<String> held, List<String> aliases) {

        return aliases.stream().anyMatch(held::contains);
    }

    private boolean alreadyRecorded(SsoConnectionRecord arriving, String subject) {

        return links.findByOrganizationIdAndSsoConnectionIdAndUserId(arriving.getOrganizationId(), arriving.getId(),
                subject).isPresent();
    }

    /**
     * The Organization is read off the row {@link EntraTenantProof#connectionFor} resolved under the caller's own scope
     * rather than from the parameter, so the write and the lookup that authorised it can never name two different
     * customers - the same reason {@link SuccessionService#refuseIfPredecessorLosesADomain} takes a connection instead
     * of an id.
     *
     * <p>
     * {@code matchedAddress} is the address the member <em>held</em>, not the one they arrived with. That is the half
     * of the match the upsert one statement later destroys; the arriving address survives on {@code identity_user}
     * either way, so recording it here would record nothing that is not already somewhere else.
     *
     * <p>
     * A member with no stored address - no profile row yet, or one carrying none - falls back to the arriving address
     * and is recorded as an exact match. Claiming a rewrite needs the address it was rewritten from, and there is none.
     */
    private void save(SsoConnectionRecord arriving, String subject, String arrivingAddress, Instant now) {

        var organizationId = arriving.getOrganizationId();
        var held = directory.byIds(organizationId, List.of(subject)).stream().map(UserDirectory.DirectoryUser::email)
                .filter(address -> !isBlank(address)).findFirst().orElse(arrivingAddress);
        var matchedBy = held.strip().equalsIgnoreCase(arrivingAddress.strip())
                ? SuccessionMatchedBy.EXACT_ADDRESS
                : SuccessionMatchedBy.REWRITTEN_ADDRESS;
        links.save(SuccessionLinkRecord.builder().organizationId(organizationId).ssoConnectionId(arriving.getId())
                .userId(subject).matchedAddress(held).matchedBy(matchedBy.name()).linkedAt(now).build());
    }

    private static boolean isBlank(String value) {

        return value == null || value.isBlank();
    }
}

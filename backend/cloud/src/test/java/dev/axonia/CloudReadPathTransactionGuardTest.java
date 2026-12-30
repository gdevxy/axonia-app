package dev.axonia;

import java.util.Map;
import java.util.Set;

/**
 * The Cloud half of {@link ReadPathTransactionGuardTest}: cloud's {@code src/main/java}, with the named exemptions that
 * live in its closed modules.
 *
 * <p>
 * This half blanks the tenant-discovery client too, because closed modules inject it. {@code DuplicateAliasGuard} is a
 * {@code @Component} holding it in a field named {@code jdbc}; it escaped the older scan only because
 * {@code requireSoleHolder} is {@code void}, and resolving receivers by declared type would have walked straight into
 * it.
 *
 * <p>
 * <strong>The closed instances of the open half's rules.</strong> The flat 45-line lookahead flagged
 * {@code EntraTenantProof.graphReadsAllowed}, a three-line predicate with no repository call, only because
 * {@code recordProofFromSignIn}, thirteen lines below it, called one. The {@code public static} trap was
 * {@code EmailDomainClaims.normalised}.
 *
 * <p>
 * <strong>The transitive {@code runAs} case.</strong> {@code ConnectionTestTickets.redeem} reaches {@code runAs}
 * through {@code spend}, a single declaration, which is what lets it confer the exemption at all.
 */
class CloudReadPathTransactionGuardTest extends ReadPathTransactionGuardTest {

    /**
     * A single, named exemption - not a pattern - for a method whose {@code @Transactional} would be actively wrong
     * rather than merely unnecessary, per RULING R11. Two independent reasons, both required to hold or this exemption
     * is stale:
     * <ol>
     * <li>Annotating {@code verify} would hold a pooled connection open across {@code txtRecords.txtRecordsOf(...)}, a
     * DNS TXT lookup on a domain name the caller chose, with no bound this application controls. That is a
     * connection-pool exhaustion vector - the exact failure mode this entire plan exists to remove - so fixing a
     * connection-count problem by creating a worse one is not a trade this guard will force.
     * <li>On the other side of that trade there is little to win. {@code verify} makes one repository call of its own
     * ({@code repository.findByOrganizationIdAndDomain}), and on the success path a second checkout inside
     * {@code EmailDomainProof.stamp} - a bean of its own, already {@code @Transactional}, split out from this class for
     * precisely this reason (see that class's own javadoc), and one an annotation here would collapse into this
     * transaction. So the saving is real but small, and it does not pay for holding a connection across a DNS lookup
     * that may never answer. This is emphatically NOT the claim that the method "makes one call so a transaction buys
     * nothing" - see the class javadoc on why counting a body's own calls understates the cost, and why call-count is
     * never a reason on its own.
     * </ol>
     * Reason 1 is the whole of this exemption, so its staleness trigger is reason 1's: if {@code verify} ever stops
     * calling the resolver, delete this entry and annotate the method like any other read this guard names.
     * {@link #namedExemptionsStillMakeTheOutboundCallTheirReasonNames} fails the build if it does, rather than leaving
     * that promise to this prose. Deliberately a named single method, not a pattern keyed on "network I/O" or "a single
     * repository call": either pattern would silently exempt a future method nobody has reasoned about, which is the
     * one way a structural guard rots. Named the way this repository already excludes a single, reasoned finding
     * elsewhere - {@code config/spotbugs-exclude-cloud.xml}'s {@code <Match>} entries, the JaCoCo {@code <excludes>}
     * list - one entry, one reason, inline, never a broadened rule.
     */
    private static final String EMAIL_DOMAIN_CLAIMS_VERIFY = "src/main/java/dev/axonia/broker/application/EmailDomainClaims.java#verify";

    /**
     * The third named exemption, on its own reasons - never folded into {@link #EMAIL_DOMAIN_CLAIMS_VERIFY} as "the
     * identity module's outbound domain proofs", which is precisely the broadened rule RULING R11 forbids:
     * <ol>
     * <li>Annotating {@code prove} would hold a pooled connection across {@code directory.tenantOf(domain)}, an
     * unauthenticated fetch of {@code https://login.microsoftonline.com/<domain>/v2.0/.well-known/openid-configuration}
     * over a {@code RestClient} - see {@code MicrosoftDiscoveryTenantDirectory}. The domain in that URL is chosen by
     * whoever is claiming it, exactly as the DNS name in {@code verify} is, and {@code DataSourceTransactionManager
     * .doBegin} acquires the connection eagerly, so the connection would be bound from method entry through the whole
     * round trip and its timeout. That is the pool-exhaustion vector this plan exists to remove.
     * <li>On the other side of that trade, the win is one checkout: {@code prove} reads
     * {@code connections.findByOrganizationIdAndTenantProvedAtNotNull} through its own {@code voucherFor} helper, and
     * hands the write to {@code EmailDomainProof.stampVouched}, a bean of its own whose transaction an annotation here
     * would merely collapse into this one. As with the others, that arithmetic is not the reason: reason 1 stands on
     * its own, and would stand if the saving were fourfold.
     * </ol>
     * Reason 1 is the whole of this exemption, so its staleness trigger is reason 1's: if {@code prove} ever stops
     * asking the directory port, delete this entry and annotate the method like any other read.
     * {@link #namedExemptionsStillMakeTheOutboundCallTheirReasonNames} fails the build if the lookup goes, and - since
     * that check reads {@code prove}'s own body - if it is merely moved to a sibling in the same file.
     */
    private static final String DIRECTORY_DOMAIN_PROOF_PROVE = "src/main/java/dev/axonia/broker/application/DirectoryDomainProof.java#prove";

    /**
     * The fourth named exemption, on its own reasons:
     * <ol>
     * <li>{@code runOnce} runs the platform account backfill's work between its claim and its completion, and that work
     * is the Keycloak walk. A transaction here would bind one pooled connection from the claim through the whole walk,
     * and the walk enters a {@code SubjectScope} per person, which only a freshly acquired connection honours: inside a
     * transaction every person's write would run on the claim's connection, under no subject at all.
     * <li>Each of its statements is a lease write meant to commit on its own, so that a replica starting alongside sees
     * the claim at once. A transaction would hide the claim until the walk ends, and two replicas would both walk.
     * </ol>
     * Reason 1 is the whole of this exemption, so its staleness trigger is reason 1's: if {@code runOnce} ever stops
     * running the work it is handed, delete this entry and annotate the method like any other.
     * {@link #namedExemptionsStillMakeTheOutboundCallTheirReasonNames} fails the build if it does.
     */
    private static final String PLATFORM_ACCOUNT_BACKFILL_RUN_ONCE = "src/main/java/dev/axonia/broker/adapter/out/persistence/PlatformAccountBackfillLedger.java#runOnce";

    /**
     * The fifth named exemption, on its own reasons:
     * <ol>
     * <li>Annotating {@code submit} would hold a pooled connection across {@code dispatcher.dispatch(...)}, the
     * outbound mail of the report, an HTTP request with a five second timeout. The class states that it must run
     * without a transaction for exactly this reason, and it is ordered around it: the pending receipt is committed
     * before the send so a failed send is a measurable {@code FAILED} row rather than a report nobody knows was
     * attempted.
     * <li>Both receipt writes are {@code REQUIRES_NEW} in {@code JdbcReportReceipts}, so each commits on its own. An
     * outer transaction here would merge nothing; it would only pin a second connection beside each of theirs.
     * </ol>
     * Reason 1 is the whole of this exemption, so its staleness trigger is reason 1's: if {@code submit} ever stops
     * dispatching, delete this entry and annotate the method like any other read.
     * {@link #namedExemptionsStillMakeTheOutboundCallTheirReasonNames} fails the build if it does.
     */
    private static final String REPORT_SUBMISSION_SUBMIT = "src/main/java/dev/axonia/support/application/ReportSubmission.java#submit";

    @Override
    protected Set<String> namedExemptions() {

        return Set.of(EMAIL_DOMAIN_CLAIMS_VERIFY, DIRECTORY_DOMAIN_PROOF_PROVE, PLATFORM_ACCOUNT_BACKFILL_RUN_ONCE,
                REPORT_SUBMISSION_SUBMIT);
    }

    @Override
    protected Map<String, String> outboundCallsOfNamedExemptions() {

        return Map.of(EMAIL_DOMAIN_CLAIMS_VERIFY, "txtRecords.txtRecordsOf(", DIRECTORY_DOMAIN_PROOF_PROVE,
                "directory.tenantOf(", PLATFORM_ACCOUNT_BACKFILL_RUN_ONCE, "work.run(", REPORT_SUBMISSION_SUBMIT,
                "dispatcher.dispatch(");
    }

    @Override
    protected Set<String> knownPersistencePorts() {

        return Set.of("CommunityInviteStore", "RingStore");
    }

    @Override
    protected Set<String> unspannedPoolQualifiers() {

        return Set.of("tenantDiscoveryJdbcClient");
    }

    @Override
    protected Set<String> ownedPoolConfigurations() {

        return Set.of();
    }

    @Override
    protected Set<String> transactionalPins() {

        return Set.of();
    }
}

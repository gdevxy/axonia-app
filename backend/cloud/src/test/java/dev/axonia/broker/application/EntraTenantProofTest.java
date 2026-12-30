package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionDomainStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainRepository;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntityMother;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link EntraTenantGuard} only ever compared two values the same administrator typed - the {@code aadTenantId} and the
 * first path segment of the issuer - so a connection naming another company's Microsoft directory passed every check
 * axonia had and then had that directory read.
 *
 * <p>
 * That is why {@link #aSignInWhoseTidMatchesTheClaimedTenantProvesIt()} and
 * {@link #aSignInFromADifferentTenantProvesNothing()} are a pair, and why they hold the connection identical between
 * them: the connection is the administrator's assertion, and it says the same thing in both. Only the directory the
 * sign-in token was actually issued for differs, which is the one input the old check never had and could not have - it
 * read no token at all. A test that varied the connection instead would pass under both implementations and prove
 * nothing.
 *
 * <p>
 * Runs against the real table rather than a mocked repository so the column, the round-trip and the organization
 * scoping of the lookup are exercised instead of assumed.
 */
class EntraTenantProofTest extends JdbcTestSupport {

    private static final String TENANT = "11111111-1111-1111-1111-111111111111";

    private static final String OTHER_TENANT = "22222222-2222-2222-2222-222222222222";

    private static final Instant NOW = Instant.parse("2026-08-27T10:15:30Z");

    /** A week on, so a rewrite of an existing stamp would be unmistakable rather than a rounding difference. */
    private static final Instant MUCH_LATER = Instant.parse("2026-09-03T10:15:30Z");

    @Autowired
    private SsoConnectionRepository connectionRows;

    private SsoConnectionStore repository;

    @Autowired
    private SsoConnectionDomainRepository domainRepository;

    /** Named for what it does at the call sites: it is the gate every Microsoft Graph read passes through. */
    private EntraTenantProof guard;

    @BeforeEach
    void setUp() {

        repository = new JdbcSsoConnectionStore(connectionRows);
        guard = new EntraTenantProof(repository, new JdbcSsoConnectionDomainStore(domainRepository),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ── the proof ────────────────────────────────────────────────────────────

    /**
     * The tenant id and the issuer are both typed by the same administrator, so agreeing with each other proves nothing
     * about who owns the directory. Graph reads stay off until somebody from that tenant has actually signed in through
     * this connection.
     */
    @Test
    void graphReadsStayOffUntilSomeoneFromThatTenantHasSignedIn() {

        var connection = givenEntraConnection("acme", "11111111-1111-1111-1111-111111111111");

        assertThat(guard.graphReadsAllowed(connection)).isFalse();
    }

    @Test
    void aSignInWhoseTidMatchesTheClaimedTenantProvesIt() {

        var connection = givenEntraConnection("acme", "11111111-1111-1111-1111-111111111111");

        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), "11111111-1111-1111-1111-111111111111");

        assertThat(guard.graphReadsAllowed(reload(connection))).isTrue();
    }

    /**
     * The token's {@code identity_provider} carries the alias of whichever domain the member arrived on, and a second
     * domain's alias lives only in {@code sso_connection_domain} - no {@code sso_connection} row holds it. Without
     * resolving through the route, this proof could never be recorded for a member who signed in on anything but the
     * connection's first domain.
     */
    @Test
    void aSignInThroughTheConnectionsSecondDomainAliasStillProvesIt() {

        var connection = givenEntraConnection("acme", TENANT);
        domainRepository.save(SsoConnectionDomainEntity.builder().ssoConnectionId(connection.getId())
                .organizationId("acme").domain("acme.co.uk").keycloakIdpAlias("acme-entra--acme-co-uk").build());

        guard.recordProofFromSignIn("acme", "acme-entra--acme-co-uk", TENANT);

        assertThat(guard.graphReadsAllowed(reload(connection))).isTrue();
    }

    @Test
    void aSignInFromADifferentTenantProvesNothing() {

        var connection = givenEntraConnection("acme", "11111111-1111-1111-1111-111111111111");

        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), "22222222-2222-2222-2222-222222222222");

        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    @Test
    void theProofIsStampedFromTheClockRatherThanTheDatabase() {

        // given
        var connection = givenEntraConnection("acme", TENANT);

        // when
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // then
        assertThat(reload(connection).getTenantProvedAt()).isEqualTo(NOW);
    }

    @Test
    void aDirectoryIdInTheOtherCaseStillProvesIt() {

        // given - Entra renders a directory id in either case, and the administrator may have typed either
        var connection = givenEntraConnection("acme", TENANT.toUpperCase(Locale.ROOT));

        // when
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(connection))).isTrue();
    }

    @Test
    void aSecondSignInDoesNotRewriteAProofAlreadyRecorded() {

        // given - proved a week ago; this runs on the first request of every sign-in window, so it must settle
        var connection = givenEntraConnection("acme", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // when - the same member signs in again a week later, through a guard whose clock has moved on
        var laterGuard = new EntraTenantProof(repository, new JdbcSsoConnectionDomainStore(domainRepository),
                Clock.fixed(MUCH_LATER, ZoneOffset.UTC));
        laterGuard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // then - the stamp still records the FIRST proof, so a later sign-in cannot walk it forward
        assertThat(reload(connection).getTenantProvedAt()).isEqualTo(NOW);
    }

    /**
     * The SAML arm has two trust roots, and this row rests on the customer's own: a pasted certificate, taken by
     * {@code SsoProviderConfigMapper} out of unsigned metadata XML. An attacker who pastes metadata naming the victim's
     * {@code sts.windows.net} entity id alongside a certificate they generated can sign an assertion carrying any
     * {@code tenantid} they choose, so the tid below agrees with the stored tenant and still proves nothing.
     */
    @Test
    void aSamlSignInOnAPastedCertificateProvesNothing() {

        var connection = repository.save(samlEntra("acme-entra-saml", SamlTrustRoot.PASTED_CERTIFICATE));

        guard.recordProofFromSignIn("acme", "acme-entra-saml", TENANT);

        assertThat(reload(connection).getTenantProvedAt()).isNull();
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    /**
     * The other root. Keycloak downloaded the validating certificates from the federation-metadata address axonia
     * derived from the tenant and the application id, which is Microsoft's endpoint, so the {@code tenantid} on the
     * assertion is Microsoft's word exactly as an OIDC {@code tid} is.
     */
    @Test
    void aSamlSignInOnMicrosoftsDownloadedCertificatesProvesTheTenant() {

        var connection = repository.save(samlEntra("acme-entra-saml", SamlTrustRoot.DESCRIPTOR_URL));

        guard.recordProofFromSignIn("acme", "acme-entra-saml", TENANT);

        assertThat(reload(connection).getTenantProvedAt()).isEqualTo(NOW);
        assertThat(guard.graphReadsAllowed(reload(connection))).isTrue();
    }

    /**
     * A row written before the column existed, or a DRAFT. Unknown is refused rather than guessed: the column ships
     * with no backfill precisely because {@code metadata_confirmed_at} cannot tell what Keycloak holds.
     */
    @Test
    void aSamlRowWithNoRecordedTrustRootProvesNothing() {

        var connection = repository.save(samlEntra("acme-entra-saml", null));

        guard.recordProofFromSignIn("acme", "acme-entra-saml", TENANT);

        assertThat(reload(connection).getTenantProvedAt()).isNull();
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    /**
     * The read path holds the line on its own: a stamp on a row that has since fallen to a pasted certificate reads
     * nothing, whatever wrote it.
     */
    @Test
    void aStampOnAPastedCertificateRowStillReadsNoDirectory() {

        var connection = repository.save(samlEntra("acme-entra-saml", SamlTrustRoot.PASTED_CERTIFICATE));
        repository.stampTenantProvedAt("acme", connection.getId(), NOW);

        assertThat(reload(connection).getTenantProvedAt()).isEqualTo(NOW);
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    /**
     * A repointed tenant and a fall to {@code PASTED_CERTIFICATE} both drop the stamp; a null root - the SAML-draft
     * save, which hands Keycloak nothing at all - keeps it for the later ENABLED save to judge. That kept stamp still
     * reads no directory in the meantime: {@link #aSamlRowWithNoRecordedTrustRootProvesNothing} covers
     * {@code graphReadsAllowed} refusing a row whose stored root is null, whatever wrote the stamp.
     */
    @Test
    void aSamlProofDoesNotSurviveFallingBackToAPastedCertificate() {

        var connection = repository.save(samlEntra("acme-entra-saml", SamlTrustRoot.DESCRIPTOR_URL));
        guard.recordProofFromSignIn("acme", "acme-entra-saml", TENANT);

        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, SamlTrustRoot.DESCRIPTOR_URL))
                .isEqualTo(NOW);
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, SamlTrustRoot.PASTED_CERTIFICATE))
                .isNull();
        // A draft save hands Keycloak nothing, so it carries no root of its own and cannot have moved the
        // connection onto a pasted certificate: the stamp is left for the later ENABLED save to judge.
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, null)).isEqualTo(NOW);
    }

    @Test
    void anOidcProofIgnoresTheSamlTrustRoot() {

        var connection = givenEntraConnection("acme", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // PASTED_CERTIFICATE is the discriminating value: putsASamlRowOnAPastedCertificate is false for a
        // non-SAML row whatever root it is asked about, so an OIDC proof survives even this one.
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, SamlTrustRoot.PASTED_CERTIFICATE))
                .isEqualTo(NOW);
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, null)).isEqualTo(NOW);
    }

    /**
     * Two members of one Organization signing in inside the same window - two pods, or the just-in-time filter's
     * recently-seen map cold after a deploy - both read a null stamp and both go on to write. Going through
     * {@link #guard} twice would not model that: the second call re-reads an already-stamped row and short-circuits, so
     * the write is never reached. The two writes are therefore issued directly, which is what two callers who both
     * observed a null stamp actually do.
     *
     * <p>
     * An entity save would compare {@code @Version} here and throw {@code OptimisticLockingFailureException} at the
     * loser, straight through the servlet chain as a 500 on an ordinary page load - most likely during the rollout,
     * when every Entra connection is unproved and a whole workforce signs in. The conditional UPDATE makes the loser
     * match zero rows instead.
     */
    @Test
    void twoWritersWhoBothSawAnUnprovedRowNeitherThrowNorOverwriteEachOther() {

        // given
        var connection = givenEntraConnection("acme", TENANT);
        var version = reload(connection).getVersion();

        // when - both writers proceed, the second carrying a different instant
        repository.stampTenantProvedAt("acme", connection.getId(), NOW);
        assertThatCode(() -> repository.stampTenantProvedAt("acme", connection.getId(), MUCH_LATER))
                .doesNotThrowAnyException();

        // then - the winner's stamp stands, and no optimistic-lock version was consumed to get it
        var after = reload(connection);
        assertThat(after.getTenantProvedAt()).isEqualTo(NOW);
        assertThat(after.getVersion()).isEqualTo(version);
    }

    @Test
    void aStampNeverCrossesIntoAnotherOrganization() {

        // given - the UPDATE is keyed by id, and id alone would be enough to reach any row in the table
        var globex = givenEntraConnection("globex", TENANT);

        // when
        repository.stampTenantProvedAt("acme", globex.getId(), NOW);

        // then
        assertThat(reload(globex).getTenantProvedAt()).isNull();
    }

    /**
     * Both trust roots come back exactly as stored, and a row nobody has written one on reads null rather than
     * defaulting to either - the column is unrecorded, not a guess.
     */
    @Test
    void theTrustRootRoundTripsThroughTheColumn() {

        // given - one row per case: each named root, and one that has never had a value written. Distinct tenant ids,
        // because uq_sso_connection_aad_tenant_id is unique across the whole table, not per organization.
        var descriptor = repository.save(connectionBuilder("acme", "acme-entra-saml").protocol(SsoProtocol.SAML)
                .provider(IdpProvider.ENTRA).aadTenantId(TENANT).samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL).build());
        var pasted = repository.save(
                connectionBuilder("acme", "acme-entra-saml-2").protocol(SsoProtocol.SAML).provider(IdpProvider.ENTRA)
                        .aadTenantId(OTHER_TENANT).samlTrustRoot(SamlTrustRoot.PASTED_CERTIFICATE).build());
        var unrecorded = repository.save(connectionBuilder("acme", "acme-entra-saml-3").protocol(SsoProtocol.SAML)
                .provider(IdpProvider.ENTRA).aadTenantId("33333333-3333-3333-3333-333333333333").build());

        // when / then - each reads back exactly what was written
        assertThat(reload(descriptor).getSamlTrustRoot()).isEqualTo(SamlTrustRoot.DESCRIPTOR_URL);
        assertThat(reload(pasted).getSamlTrustRoot()).isEqualTo(SamlTrustRoot.PASTED_CERTIFICATE);
        assertThat(reload(unrecorded).getSamlTrustRoot()).isNull();
    }

    /**
     * The column is the enum's, not a free string, and the CHECK constraint is what keeps it so. Without it a caller
     * writing a value {@link SamlTrustRoot#storedOrNull} cannot parse would store fine and then throw on every read of
     * the row, which is the proof path and the console both.
     */
    @Test
    void aTrustRootTheEnumDoesNotNameIsRefusedByTheColumn() {

        // given / when / then
        assertThatThrownBy(() -> connectionRows.save(SsoConnectionEntityMother.entra()
                .keycloakIdpAlias("acme-entra-saml-4").protocol(SsoProtocol.SAML.name())
                .aadTenantId("44444444-4444-4444-4444-444444444444").samlTrustRoot("BOGUS").build()))
                .hasMessageContaining("sso_connection_saml_trust_root_check");
    }

    @Test
    void aSignInThroughANonEntraConnectionProvesNothing() {

        // given - a generic OIDC connection reads no Microsoft directory, so nothing about it is provable
        var connection = repository
                .save(connectionBuilder("acme", "acme-okta").provider(IdpProvider.GENERIC_OIDC).build());

        // when
        guard.recordProofFromSignIn("acme", "acme-okta", TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    @Test
    void anEntraConnectionCarryingNoTenantProvesNothing() {

        // given - the V9 backfill can produce provider=ENTRA with no tenant at all
        var connection = repository.save(connectionBuilder("acme", "acme-entra").provider(IdpProvider.ENTRA).build());

        // when
        guard.recordProofFromSignIn("acme", "acme-entra", TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    @Test
    void anEntraConnectionWhoseTenantIsAllWhitespaceProvesNothing() {

        // given - a blank tenant names no directory, so no sign-in can ever agree with it
        var connection = givenEntraConnection("acme", "   ");

        // when
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // then - and re-saving the row with the same blank value still leaves it unproved
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), "   ", null)).isNull();
    }

    @Test
    void aSignInInOneOrganizationCannotProveAnotherOrganizationsConnection() {

        // given - the alias is realm-global, so the lookup has to be scoped or a legacy shared alias would carry a
        // proof across the boundary it exists to hold
        var globex = givenEntraConnection("globex", TENANT);

        // when
        guard.recordProofFromSignIn("acme", globex.getKeycloakIdpAlias(), TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(globex))).isFalse();
    }

    @Test
    void aSignInNamingNoConnectionAtAllProvesNothing() {

        // given
        var connection = givenEntraConnection("acme", TENANT);

        // when - a social login carries an identity_provider of 'google', which matches no sso_connection row
        guard.recordProofFromSignIn("acme", "google", TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    @Test
    void aCallerCarryingNeitherClaimNeverReachesTheDatabase() {

        // given - most requests are not brokered Entra sign-ins at all
        var connection = givenEntraConnection("acme", TENANT);

        // when
        guard.recordProofFromSignIn("acme", null, TENANT);
        guard.recordProofFromSignIn("acme", "  ", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), null);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), " ");
        guard.recordProofFromSignIn(null, connection.getKeycloakIdpAlias(), TENANT);

        // then
        assertThat(guard.graphReadsAllowed(reload(connection))).isFalse();
    }

    // ── the proof does not survive a change of directory ─────────────────────

    @Test
    void repointingTheConnectionAtAnotherDirectoryDropsTheProof() {

        // given - a connection proved against the Organization's own directory
        var connection = givenEntraConnection("acme", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // when / then - spending that proof on somebody else's directory is the whole exploit with one extra step
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), OTHER_TENANT, null)).isNull();
    }

    @Test
    void anUpdateThatLeavesTheDirectoryAloneKeepsTheProof() {

        // given
        var connection = givenEntraConnection("acme", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // when / then - including a re-typing in the other case, which names the same directory
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT, null)).isEqualTo(NOW);
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), TENANT.toUpperCase(Locale.ROOT), null))
                .isEqualTo(NOW);
    }

    @Test
    void aConnectionThatStopsNamingADirectoryDropsTheProof() {

        // given - leaving ENTRA, or being saved as a draft with no tenant, clears aad_tenant_id
        var connection = givenEntraConnection("acme", TENANT);
        guard.recordProofFromSignIn("acme", connection.getKeycloakIdpAlias(), TENANT);

        // when / then
        assertThat(EntraTenantProof.provedAtAfter(reload(connection), null, null)).isNull();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private SsoConnectionRecord givenEntraConnection(String organizationId, String aadTenantId) {

        return repository.save(connectionBuilder(organizationId, organizationId + "-entra").provider(IdpProvider.ENTRA)
                .aadTenantId(aadTenantId).build());
    }

    /**
     * OIDC by default, and that default is load-bearing rather than incidental: it is the protocol that needs no trust
     * root to prove a tenant. Most SAML rows in this class state their protocol and root explicitly through
     * {@link #samlEntra}; {@link #theTrustRootRoundTripsThroughTheColumn} builds its three inline instead, since it is
     * the one test asserting on the root itself.
     */
    private static SsoConnectionRecord.SsoConnectionRecordBuilder connectionBuilder(String organizationId,
            String alias) {

        return SsoConnectionRecord.builder().organizationId(organizationId).protocol(SsoProtocol.OIDC)
                .displayName("Directory of " + organizationId).status(SsoConnectionStatus.ENABLED)
                .emailDomains(List.of("acme.example")).keycloakIdpAlias(alias);
    }

    private static SsoConnectionRecord samlEntra(String alias, SamlTrustRoot trustRoot) {

        return connectionBuilder("acme", alias).protocol(SsoProtocol.SAML).provider(IdpProvider.ENTRA)
                .aadTenantId(TENANT).samlTrustRoot(trustRoot).build();
    }

    private SsoConnectionRecord reload(SsoConnectionRecord connection) {

        return repository.findByOrganizationIdAndId(connection.getOrganizationId(), connection.getId()).orElseThrow();
    }
}

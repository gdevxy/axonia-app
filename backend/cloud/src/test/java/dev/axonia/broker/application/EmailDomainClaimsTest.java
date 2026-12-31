package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;

import dev.axonia.broker.adapter.out.persistence.EmailDomainClaimRepository;
import dev.axonia.broker.adapter.out.persistence.JdbcEmailDomainClaimStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntityMother;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.application.port.out.TxtRecords;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Runs against the real table so the two constraints that carry the security guarantee are exercised rather than
 * assumed: one claim per domain per Organization, and one verified claim per domain across all of them.
 */
class EmailDomainClaimsTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    @Autowired
    private JdbcEmailDomainClaimStore emailDomainClaimStore;

    private static final Instant NOW = Instant.parse("2026-08-27T10:15:30Z");

    private static final String TENANT = "a1b2c3d4-0000-4000-8000-0123456789ab";

    @Autowired
    private EmailDomainClaimRepository repository;

    @Autowired
    private SsoConnectionRepository connections;

    private final EmailDomainRelease release = mock(EmailDomainRelease.class);
    private final FakeTxtRecords dns = new FakeTxtRecords();

    private EmailDomainClaims claims;

    /** The directory half is exercised in {@link DirectoryDomainProofTest}; here it answers for no domain at all. */
    @BeforeEach
    void setUp() {

        claims = claimsWhereMicrosoftPlacesEveryDomainIn(Optional.empty());
    }

    /**
     * The resolver call is network I/O against a name the caller chose, and this application has no
     * {@code LazyConnectionDataSourceProxy}: a transaction open across it holds a pooled connection for the length of
     * the lookup, and sixteen of those park the whole application's pool. The split into {@link EmailDomainProof} is
     * what keeps the boundary, and a private method could not have - a self-invocation never reaches the transactional
     * proxy - so the annotation's absence here is the load-bearing fact and is asserted as one.
     *
     * <p>
     * Asserted through the attribute source the application itself runs on, not through {@code isAnnotationPresent}, so
     * a class-level or inherited annotation counts too. {@code publicMethodsOnly} is {@code false}, as Spring's proxy
     * configuration builds it since 6.0: a non-private method resolves the same here as at runtime.
     */
    @Test
    void verifyOpensNoTransactionAroundTheResolverCall() throws NoSuchMethodException {

        var attributes = new AnnotationTransactionAttributeSource(false);

        assertThat(attributes.getTransactionAttribute(
                EmailDomainClaims.class.getDeclaredMethod("verify", String.class, String.class),
                EmailDomainClaims.class)).as("verify must open no transaction: it holds the DNS lookup").isNull();
        assertThat(attributes.getTransactionAttribute(
                EmailDomainProof.class.getDeclaredMethod("stamp", String.class, String.class, String.class),
                EmailDomainProof.class)).as("the write must genuinely be transactional, not merely annotated")
                .isNotNull();
    }

    @Test
    void aClaimRevokedWhileTheLookupWasRunningIsNotResurrected() {

        // given - the record really is published, but the claim is gone by the time the answer comes back
        publishProofFor("acme", "acme.example");
        dns.onLookup(() -> claims.revoke("acme", "acme.example"));

        // when
        var verified = claims.verify("acme", "acme.example");

        // then
        assertThat(verified).isFalse();
        assertThat(claims.claimsOf("acme")).isEmpty();
    }

    @Test
    void aClaimReissuedWhileTheLookupWasRunningIsNotProvedOnTheOldToken() {

        // given - revoked and claimed again mints a fresh token, and the record still carries the old one
        publishProofFor("acme", "acme.example");
        dns.onLookup(() -> {
            claims.revoke("acme", "acme.example");
            claims.startClaim("acme", "acme.example");
        });

        // when
        var verified = claims.verify("acme", "acme.example");

        // then
        assertThat(verified).isFalse();
        assertThat(claims.provedDomainsOf("acme")).isEmpty();
    }

    @Test
    void anOrganizationCannotHoardClaims() {

        // given - every claim is a name the application can then be asked to resolve
        for (var i = 0; i < 20; i++) {
            claims.startClaim("acme", "domain-" + i + ".example");
        }

        // then
        assertThatThrownBy(() -> claims.startClaim("acme", "one-too-many.example"))
                .isInstanceOf(ConflictException.class).hasMessageContaining("at most 20");
        // the cap never blocks re-reading a claim that already exists
        assertThat(claims.startClaim("acme", "domain-0.example").domain()).isEqualTo("domain-0.example");
    }

    @Test
    void aClaimNamesTheRecordToPublishAndTheValueItCarries() {

        // when
        var claim = claims.startClaim("acme", "acme.example");

        // then
        assertThat(claim.domain()).isEqualTo("acme.example");
        assertThat(claim.recordName()).isEqualTo("_axonia-verification.acme.example");
        assertThat(claim.recordValue()).matches("axonia-domain-verification=[0-9a-f]{32}");
        assertThat(claim.verifiedAt()).isNull();
    }

    @Test
    void aDomainRoutesNobodyUntilItsRecordIsPublished() {

        // given
        claims.startClaim("acme", "acme.example");

        // when
        var verified = claims.verify("acme", "acme.example");

        // then
        assertThat(verified).isFalse();
        assertThat(claims.provedDomainsOf("acme")).isEmpty();
    }

    @Test
    void aDnsProofRecordsItsMethod() {

        claims.startClaim("acme", "acme.example");
        var token = claims.claimsOf("acme").getFirst().recordValue();
        dns.publish("_axonia-verification.acme.example", token);

        claims.verify("acme", "acme.example");

        assertThat(claims.claimsOf("acme").getFirst().proofMethod()).isEqualTo("DNS_TXT");
    }

    @Test
    void averifiedDomainIsRoutable() {

        // given
        publishProofFor("acme", "acme.example");

        // when
        var verified = claims.verify("acme", "acme.example");

        // then
        assertThat(verified).isTrue();
        assertThat(claims.provedDomainsOf("acme")).extracting(ProvedDomain::name).containsExactly("acme.example");
        assertThat(claims.claimsOf("acme")).extracting(EmailDomainClaim::verifiedAt).containsExactly(NOW);
    }

    /** The claim is per Organization, so one tenant's verification never routes another tenant's domain. */
    @Test
    void averificationBelongingToAnotherOrganizationDoesNotCount() {

        // given
        publishProofFor("acme", "acme.example");
        claims.verify("acme", "acme.example");

        // then
        assertThat(claims.provedDomainsOf("globex")).isEmpty();
    }

    @Test
    void aRecordCarryingAnotherOrganizationsTokenDoesNotVerify() {

        // given - globex publishes acme's proof under acme.example, which is the squat this class exists to stop
        var acmeProof = claims.startClaim("acme", "acme.example");
        claims.startClaim("globex", "acme.example");
        dns.publish(acmeProof.recordName(), acmeProof.recordValue());

        // when
        var verified = claims.verify("globex", "acme.example");

        // then
        assertThat(verified).isFalse();
        assertThat(claims.provedDomainsOf("globex")).isEmpty();
    }

    @Test
    void aDomainAlreadyProvedByAnotherOrganizationCannotBeProvedAgain() {

        // given - both really can publish under the domain; the database still admits only one holder
        publishProofFor("acme", "acme.example");
        claims.verify("acme", "acme.example");
        var globexProof = claims.startClaim("globex", "acme.example");
        dns.publish(globexProof.recordName(), globexProof.recordValue());

        // then
        assertThatThrownBy(() -> claims.verify("globex", "acme.example")).isInstanceOf(ConflictException.class)
                .hasMessageContaining("acme.example");
    }

    @Test
    void reclaimingADomainKeepsTheRecordAlreadyPublishedForIt() {

        // given
        var first = claims.startClaim("acme", "acme.example");

        // when
        var second = claims.startClaim("acme", "acme.example");

        // then
        assertThat(second.recordValue()).isEqualTo(first.recordValue());
        assertThat(claims.claimsOf("acme")).hasSize(1);
    }

    @Test
    void aDomainIsClaimedLowerCasedWhateverCaseItWasTypedIn() {

        // given - two casings are one domain, and the cross-Organization index compares the stored string
        var claim = claims.startClaim("acme", "  ACME.Example  ");

        // then
        assertThat(claim.domain()).isEqualTo("acme.example");
        assertThat(claims.claimsOf("acme")).extracting(EmailDomainClaim::domain).containsExactly("acme.example");
    }

    @Test
    void averifiedDomainIsFoundAgainWhateverCaseItIsAskedAbout() {

        // given
        publishProofFor("acme", "acme.example");

        // when
        var verified = claims.verify("acme", "ACME.EXAMPLE");

        // then
        assertThat(verified).isTrue();
    }

    @Test
    void aMalformedDomainIsRefusedBeforeAnyLookup() {

        // then - the claimed name composes the DNS lookup, so it never leaves this class unvalidated
        assertThatThrownBy(() -> claims.startClaim("acme", "not a domain")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> claims.startClaim("acme", "localhost")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> claims.verify("acme", "dns://evil.example/x")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> claims.startClaim("acme", "-acme.example")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> claims.startClaim("acme", "acme-.example")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> claims.startClaim("acme", overLongDomain())).isInstanceOf(ValidationException.class);
        assertThat(dns.asked()).isEmpty();
    }

    @Test
    void verifyingADomainNobodyClaimedIsNotFound() {

        assertThatThrownBy(() -> claims.verify("acme", "acme.example")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void revokingAClaimStopsTheDomainBeingRoutable() {

        // given
        publishProofFor("acme", "acme.example");
        claims.verify("acme", "acme.example");

        // when
        claims.revoke("acme", "acme.example");

        // then
        assertThat(claims.provedDomainsOf("acme")).isEmpty();
        assertThat(claims.claimsOf("acme")).isEmpty();
        verify(release).free("acme", List.of("acme.example"));
    }

    @Test
    void claimsAreListedForTheAskingOrganizationOnly() {

        // given
        claims.startClaim("acme", "acme.corp");
        claims.startClaim("acme", "acme.example");
        claims.startClaim("globex", "globex.example");

        // then
        assertThat(claims.claimsOf("acme")).extracting(EmailDomainClaim::domain).containsExactly("acme.corp",
                "acme.example");
    }

    /**
     * The rule {@link EmailDomainClaims#revokeVouchedBy} exists for. A directory proof rests on the connection's tenant
     * stamp and on nothing else, so the moment that stamp is cleared - by a repoint, or by the connection being deleted
     * - the domain it vouched for stops being proved. A vouched domain that outlived its stamp would let an
     * administrator prove a domain against their own directory and then spend it against somebody else's.
     */
    @Test
    void aClearedTenantStampTakesEveryDomainItVouchedForWithIt() {

        // given - one domain proved by the directory this connection proved, one proved by its own DNS record
        var voucher = provedEntraConnection();
        var vouching = claimsWhereMicrosoftPlacesEveryDomainIn(Optional.of(TENANT));
        vouching.startClaim("acme", "contoso.onmicrosoft.com");
        vouching.verifyViaDirectory("acme", "contoso.onmicrosoft.com");
        publishProofFor("acme", "acme.example");
        claims.verify("acme", "acme.example");
        assertThat(claims.provedDomainsOf("acme")).extracting(ProvedDomain::name).containsExactly("acme.example",
                "contoso.onmicrosoft.com");

        // when
        claims.revokeVouchedBy("acme", voucher.getId());
        verify(release).free("acme", List.of("contoso.onmicrosoft.com"));

        // then - the vouched domain is unproved, and the DNS-proved one is left exactly alone
        assertThat(claims.provedDomainsOf("acme")).extracting(ProvedDomain::name).containsExactly("acme.example");
        assertThat(repository.findByOrganizationIdAndVouchedByConnectionId("acme", voucher.getId())).isEmpty();
        assertThat(claims.claimsOf("acme")).extracting(EmailDomainClaim::domain, EmailDomainClaim::proofMethod)
                .containsExactly(tuple("acme.example", "DNS_TXT"), tuple("contoso.onmicrosoft.com", null));
    }

    /** The claim itself survives, so an administrator can prove the domain again rather than start it over. */
    @Test
    void aRevokedVouchingKeepsTheClaimAndItsPublishedRecord() {

        // given
        var voucher = provedEntraConnection();
        var vouching = claimsWhereMicrosoftPlacesEveryDomainIn(Optional.of(TENANT));
        var claim = vouching.startClaim("acme", "contoso.onmicrosoft.com");
        vouching.verifyViaDirectory("acme", "contoso.onmicrosoft.com");

        // when
        claims.revokeVouchedBy("acme", voucher.getId());

        // then
        assertThat(claims.claimsOf("acme")).extracting(EmailDomainClaim::recordValue)
                .containsExactly(claim.recordValue());
        // and proving it again through the same connection puts it back
        assertThat(vouching.verifyViaDirectory("acme", "contoso.onmicrosoft.com")).isTrue();
        assertThat(claims.provedDomainsOf("acme")).extracting(ProvedDomain::name)
                .containsExactly("contoso.onmicrosoft.com");
    }

    @Test
    void aConnectionThatVouchedForNothingFreesNothing() {

        claims.revokeVouchedBy("acme", 1L);

        verify(release, never()).free(any(), any());
    }

    /** An Entra connection whose directory has been proved by a real sign-in, which is what a vouching rests on. */
    private SsoConnectionEntity provedEntraConnection() {

        return connections.save(SsoConnectionEntityMother.entra().organizationId("acme").aadTenantId(TENANT)
                .keycloakIdpAlias("acme-entra").tenantProvedAt(NOW).build());
    }

    /** Microsoft placing every domain it is asked about in {@code tenant}, or in no directory at all when empty. */
    private EmailDomainClaims claimsWhereMicrosoftPlacesEveryDomainIn(Optional<String> tenant) {

        var proof = new EmailDomainProof(emailDomainClaimStore, release, Clock.fixed(NOW, ZoneOffset.UTC));
        return new EmailDomainClaims(emailDomainClaimStore, dns, proof,
                new DirectoryDomainProof(ssoConnectionStore, domain -> tenant, proof), release);
    }

    /** 254 characters of otherwise well-formed labels: one past what the column and DNS itself hold. */
    private static String overLongDomain() {

        return "a".repeat(63) + "." + "a".repeat(63) + "." + "a".repeat(63) + "." + "a".repeat(62);
    }

    /** Claims the domain and publishes exactly the record its claim asks for. */
    private void publishProofFor(String organizationId, String domain) {

        var claim = claims.startClaim(organizationId, domain);
        dns.publish(claim.recordName(), claim.recordValue());
    }

    /** Stateful stand-in for a resolver: a name has whatever was published at it, and nothing otherwise. */
    private static final class FakeTxtRecords implements TxtRecords {

        private final Map<String, List<String>> published = new HashMap<>();

        private final List<String> asked = new ArrayList<>();

        private Runnable duringLookup = () -> {
        };

        void publish(String name, String value) {

            published.put(name, List.of(value));
        }

        /** Runs while a lookup is in flight, which is where a concurrent revoke or re-claim lands. */
        void onLookup(Runnable action) {

            duringLookup = action;
        }

        List<String> asked() {

            return asked;
        }

        @Override
        public List<String> txtRecordsOf(String name) {

            asked.add(name);
            duringLookup.run();
            return published.getOrDefault(name, List.of());
        }
    }
}

package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;

import dev.axonia.broker.adapter.out.persistence.EmailDomainClaimEntity;
import dev.axonia.broker.adapter.out.persistence.EmailDomainClaimRepository;
import dev.axonia.broker.adapter.out.persistence.JdbcEmailDomainClaimStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntityMother;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.port.out.MicrosoftTenantDirectory;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * The proof rule, adversarially. Both halves are required, and the failing cases below are the reason: with Microsoft
 * alone, an administrator types a published tenant GUID and claims that tenant's domains; with the stamp alone, nothing
 * has been said about this domain at all.
 *
 * <p>
 * Both halves together are still weaker than a DNS proof, which is why the rule reaches only the names Microsoft issues
 * and operates. Every domain below is therefore a {@code *.onmicrosoft.com} name, not because that reads naturally but
 * because a real domain is refused before the rule is consulted at all - and the tests that hold the two halves apart
 * would stop discriminating if they were refused for the name instead.
 *
 * <p>
 * Runs against the real table rather than a fake repository, so a refusal is a refusal by the rule and not by a fixture
 * that never held the claim: every case starts from a claim genuinely on file, which is the state an attacker would be
 * in.
 */
class DirectoryDomainProofTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    @Autowired
    private JdbcEmailDomainClaimStore emailDomainClaimStore;

    private static final String ORG = "org-acme";
    private static final String OTHER_ORG = "org-globex";
    private static final String TENANT = "a1b2c3d4-0000-4000-8000-0123456789ab";
    private static final String OTHER_TENANT = "b2c3d4e5-0000-4000-8000-123456789abc";
    private static final Instant NOW = Instant.parse("2026-09-05T08:30:00Z");

    @Autowired
    private EmailDomainClaimRepository claims;

    @Autowired
    private SsoConnectionRepository connections;

    @Test
    void provesWhenMicrosoftNamesTheDirectoryAConnectionHasProved() {

        // given
        claim(ORG, "contoso.onmicrosoft.com");
        var voucher = provedConnection(TENANT);

        // when
        var proved = proofVouching(TENANT).prove(ORG, "contoso.onmicrosoft.com");

        // then
        assertThat(proved).isTrue();
        var stamped = claims.findByOrganizationIdAndDomain(ORG, "contoso.onmicrosoft.com").orElseThrow();
        assertThat(stamped.getVerifiedAt()).isEqualTo(NOW);
        assertThat(stamped.getProofMethod()).isEqualTo("MICROSOFT_DIRECTORY");
        assertThat(stamped.getVouchedByConnectionId()).isEqualTo(voucher.getId());
    }

    /**
     * The squat vector the {@code *.onmicrosoft.com} narrowing exists to close, and the most important refusal here.
     * Every other half of the rule is satisfied: Microsoft genuinely maps the domain to the directory, and this
     * Organization genuinely holds a connection that proved that directory. It is refused anyway, because earning the
     * stamp needs only the ability to authenticate at the tenant - which every employee has and many B2B guests do -
     * while owning {@code contoso.com} needs control of its zone. See {@link DirectoryDomainProof}'s javadoc.
     */
    @Test
    void refusesACustomDomainMicrosoftGenuinelyMapsToTheProvedDirectory() {

        // given - an employee's own axonia Organization, their own app registration, their own real sign-in
        claim(ORG, "contoso.com");
        provedConnection(TENANT);

        // when - Microsoft confirms contoso.com belongs to exactly the directory that was proved
        var proved = proofVouching(TENANT).prove(ORG, "contoso.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "contoso.com")).isNull();
    }

    /**
     * The zone is matched on a label boundary, so a name that merely ends in those letters is not Microsoft's, nor is
     * one that merely starts with them, and the apex belongs to no tenant at all. A bare
     * {@code endsWith("onmicrosoft.com")} accepts the first of the three, and that is a name anybody can register.
     */
    @Test
    void refusesANameThatOnlyLooksLikeMicrosoftsZone() {

        // given - everything else about the rule is satisfied, so only the name can be doing the refusing
        provedConnection(TENANT);
        var proof = proofVouching(TENANT);

        // then
        for (var impostor : List.of("evilonmicrosoft.com", "onmicrosoft.com.attacker.example", "onmicrosoft.com")) {
            claim(ORG, impostor);
            assertThat(proof.prove(ORG, impostor)).as(impostor).isFalse();
            assertThat(verifiedAtOf(ORG, impostor)).as(impostor).isNull();
        }
    }

    @Test
    void refusesWhenMicrosoftVouchesButNoConnectionHasProvedThatDirectory() {

        // given - the administrator typed a real directory id, which is all Microsoft's answer establishes
        claim(ORG, "contoso.onmicrosoft.com");
        connections.save(entra(TENANT).organizationId(ORG).build());

        // when
        var proved = proofVouching(TENANT).prove(ORG, "contoso.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "contoso.onmicrosoft.com")).isNull();
    }

    @Test
    void theConnectionThatDeclaresTheDomainVouchesForItBeforeAnyOther() {

        // given
        claim(ORG, "contoso.onmicrosoft.com");
        connections.save(entra(TENANT).organizationId(ORG).status(SsoConnectionStatus.DRAFT.name())
                .tenantProvedAt(Instant.EPOCH).build());
        var declaring = connections.save(entra(TENANT).organizationId(ORG).tenantProvedAt(Instant.EPOCH)
                .keycloakIdpAlias("acme-declaring").emailDomains("Contoso.onmicrosoft.com").build());

        // when
        proofVouching(TENANT).prove(ORG, "contoso.onmicrosoft.com");

        // then
        assertThat(claims.findByOrganizationIdAndDomain(ORG, "contoso.onmicrosoft.com").orElseThrow()
                .getVouchedByConnectionId()).isEqualTo(declaring.getId());
    }

    @Test
    void refusesWhenADirectoryIsProvedButMicrosoftNamesADifferentOne() {

        // given - another tenant's initial name, claimed by an Organization that has proved a different directory
        claim(ORG, "contoso.onmicrosoft.com");
        provedConnection(TENANT);

        // when
        var proved = proofVouching(OTHER_TENANT).prove(ORG, "contoso.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "contoso.onmicrosoft.com")).isNull();
    }

    @Test
    void refusesWhenMicrosoftNamesNoDirectoryAtAll() {

        // given
        claim(ORG, "okok.onmicrosoft.com");
        provedConnection(TENANT);

        // when
        var proved = proofVouchingNothing().prove(ORG, "okok.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "okok.onmicrosoft.com")).isNull();
    }

    @Test
    void refusesASamlConnectionOnAPastedCertificateEvenWhenItCarriesAStamp() {

        // given - a stamp on the administrator's own key proves nothing, whatever wrote it
        claim(ORG, "acme.onmicrosoft.com");
        connections.save(entra(TENANT).organizationId(ORG).protocol(SsoProtocol.SAML.name())
                .samlTrustRoot(SamlTrustRoot.PASTED_CERTIFICATE.name()).tenantProvedAt(Instant.EPOCH).build());

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "acme.onmicrosoft.com")).isNull();
    }

    @Test
    void vouchesThroughASamlConnectionProvedOnMicrosoftsDownloadedCertificates() {

        // given - the same stamp, earned on keys Keycloak fetched from Microsoft, is as good as an OIDC one
        claim(ORG, "acme.onmicrosoft.com");
        var voucher = connections.save(entra(TENANT).organizationId(ORG).protocol(SsoProtocol.SAML.name())
                .samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL.name()).tenantProvedAt(Instant.EPOCH).build());

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then
        assertThat(proved).isTrue();
        var stamped = claims.findByOrganizationIdAndDomain(ORG, "acme.onmicrosoft.com").orElseThrow();
        assertThat(stamped.getVerifiedAt()).isEqualTo(NOW);
        assertThat(stamped.getProofMethod()).isEqualTo("MICROSOFT_DIRECTORY");
        assertThat(stamped.getVouchedByConnectionId()).isEqualTo(voucher.getId());
    }

    @Test
    void refusesAConnectionAnotherOrganizationProvedTheDirectoryWith() {

        // given - the stamp belongs to whoever signed in through it, not to whoever names the same directory
        claim(ORG, "acme.onmicrosoft.com");
        connections.save(entra(TENANT).organizationId(OTHER_ORG).tenantProvedAt(Instant.EPOCH).build());

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "acme.onmicrosoft.com")).isNull();
    }

    @Test
    void refusesAConnectionThatDoesNotFederateEntra() {

        // given - a stamp is only Microsoft's word where Microsoft issued the token behind it
        claim(ORG, "acme.onmicrosoft.com");
        connections.save(entra(TENANT).organizationId(ORG).provider(IdpProvider.GENERIC_OIDC.name())
                .tenantProvedAt(Instant.EPOCH).build());

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(verifiedAtOf(ORG, "acme.onmicrosoft.com")).isNull();
    }

    @Test
    void provesNothingForADomainNobodyClaimed() {

        // given - the claim is what an administrator asked for; without one there is nothing to stamp
        provedConnection(TENANT);

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then
        assertThat(proved).isFalse();
        assertThat(claims.findByOrganizationIdAndDomain(ORG, "acme.onmicrosoft.com")).isEmpty();
    }

    @Test
    void refusesADomainAlreadyProvedByAnotherOrganization() {

        // given - a domain two Organizations both hold in Microsoft's eyes still has one holder here
        claims.save(EmailDomainClaimEntity.builder().organizationId(OTHER_ORG).domain("shared.onmicrosoft.com")
                .token("a".repeat(32)).verifiedAt(NOW).proofMethod("DNS_TXT").build());
        claim(ORG, "shared.onmicrosoft.com");
        provedConnection(TENANT);
        var proof = proofVouching(TENANT);

        // when / then
        assertThatThrownBy(() -> proof.prove(ORG, "shared.onmicrosoft.com")).isInstanceOf(ConflictException.class)
                .hasMessageContaining("shared.onmicrosoft.com");
    }

    @Test
    void findsEveryClaimOneConnectionVouchedFor() {

        // given - the revocation path: a repointed connection has to take its own vouchings down with it
        claim(ORG, "contoso.onmicrosoft.com");
        var voucher = provedConnection(TENANT);
        proofVouching(TENANT).prove(ORG, "contoso.onmicrosoft.com");

        // then
        assertThat(claims.findByOrganizationIdAndVouchedByConnectionId(ORG, voucher.getId()))
                .extracting(EmailDomainClaimEntity::getDomain).containsExactly("contoso.onmicrosoft.com");
        assertThat(claims.findByOrganizationIdAndVouchedByConnectionId(ORG, voucher.getId() + 1)).isEmpty();
        // scoped in SQL rather than left to RLS, which the owner connection these tests use would bypass anyway
        assertThat(claims.findByOrganizationIdAndVouchedByConnectionId(OTHER_ORG, voucher.getId())).isEmpty();
    }

    /**
     * A TXT record still published in the zone is a proof that stands on its own. This one does not: it stands on a
     * connection stamp that a repoint clears, so overwriting the first with the second hands a domain the Organization
     * provably owns to a revocation path it was never on.
     *
     * <p>
     * Narrowing the rule to {@code *.onmicrosoft.com} made this defence in depth rather than a live path, because
     * Microsoft publishes no TXT record for anybody in a zone it operates, so the row below could only be seeded and
     * never earned. It is kept because it is the rule the write actually holds - never overwrite a verification some
     * other method earned - and a third proof method would make it live again and inherit the protection.
     */
    @Test
    void leavesADomainAlreadyProvedByDnsAlone() {

        // given - a claim already carrying another method's proof, and the directory route hit afterwards
        claims.save(EmailDomainClaimEntity.builder().organizationId(ORG).domain("acme.onmicrosoft.com")
                .token("c".repeat(32)).verifiedAt(Instant.EPOCH).proofMethod("DNS_TXT").build());
        var voucher = provedConnection(TENANT);

        // when
        var proved = proofVouching(TENANT).prove(ORG, "acme.onmicrosoft.com");

        // then - it is verified, and it is still verified by DNS
        assertThat(proved).isTrue();
        var claim = claims.findByOrganizationIdAndDomain(ORG, "acme.onmicrosoft.com").orElseThrow();
        assertThat(claim.getProofMethod()).isEqualTo("DNS_TXT");
        assertThat(claim.getVerifiedAt()).isEqualTo(Instant.EPOCH);
        assertThat(claim.getVouchedByConnectionId()).isNull();
        assertThat(claims.findByOrganizationIdAndVouchedByConnectionId(ORG, voucher.getId())).isEmpty();
    }

    /**
     * The lookup is an unauthenticated fetch against a host and path the claimant chose, so no transaction may be open
     * across it - and the write must nonetheless be in one. Both halves are asserted through the attribute source the
     * application runs on ({@code publicMethodsOnly} {@code false}, as Spring's proxy configuration builds it), so a
     * class-level or inherited annotation counts too.
     */
    @Test
    void proveOpensNoTransactionAroundTheDirectoryLookup() throws NoSuchMethodException {

        var attributes = new AnnotationTransactionAttributeSource(false);

        assertThat(attributes.getTransactionAttribute(
                DirectoryDomainProof.class.getDeclaredMethod("prove", String.class, String.class),
                DirectoryDomainProof.class))
                .as("prove must open no transaction: it holds the Microsoft discovery fetch").isNull();
        assertThat(attributes.getTransactionAttribute(
                EmailDomainProof.class.getDeclaredMethod("stampVouched", String.class, String.class, Long.class),
                EmailDomainProof.class))
                .as("the write must genuinely be transactional, which needs a method on another bean").isNotNull();
    }

    /** The entry point administrators reach normalises and validates the domain before the rule ever sees it. */
    @Test
    void verifyViaDirectoryProvesThroughTheSameRule() {

        // given
        claim(ORG, "contoso.onmicrosoft.com");
        provedConnection(TENANT);
        var emailDomainClaims = new EmailDomainClaims(emailDomainClaimStore, name -> List.of(), emailDomainProof(),
                proofVouching(TENANT), mock(EmailDomainRelease.class));

        // when
        var proved = emailDomainClaims.verifyViaDirectory(ORG, "  CONTOSO.OnMicrosoft.com  ");

        // then
        assertThat(proved).isTrue();
        assertThat(emailDomainClaims.provedDomainsOf(ORG)).extracting(ProvedDomain::name)
                .containsExactly("contoso.onmicrosoft.com");
    }

    /** Microsoft placing every domain it is asked about in {@code tenant}. */
    private DirectoryDomainProof proofVouching(String tenant) {

        return proofAnswering(Optional.of(tenant));
    }

    /** Microsoft placing the domain in no directory at all, which is its answer for a domain it does not know. */
    private DirectoryDomainProof proofVouchingNothing() {

        return proofAnswering(Optional.empty());
    }

    private DirectoryDomainProof proofAnswering(Optional<String> tenant) {

        MicrosoftTenantDirectory directory = domain -> tenant;
        return new DirectoryDomainProof(ssoConnectionStore, directory, emailDomainProof());
    }

    /** The bean that owns the write. In production it is reached through the proxy; here it is called directly. */
    private EmailDomainProof emailDomainProof() {

        return new EmailDomainProof(emailDomainClaimStore, mock(EmailDomainRelease.class),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** An Entra connection whose directory is only what an administrator typed, until {@code tenantProvedAt} is set. */
    private static SsoConnectionEntity.SsoConnectionEntityBuilder entra(String tenant) {

        return SsoConnectionEntityMother.entra().aadTenantId(tenant);
    }

    private SsoConnectionEntity provedConnection(String tenant) {

        return connections.save(entra(tenant).organizationId(ORG).tenantProvedAt(Instant.EPOCH).build());
    }

    private void claim(String organizationId, String domain) {

        claims.save(EmailDomainClaimEntity.builder().organizationId(organizationId).domain(domain).token("b".repeat(32))
                .build());
    }

    private Instant verifiedAtOf(String organizationId, String domain) {

        return claims.findByOrganizationIdAndDomain(organizationId, domain).orElseThrow().getVerifiedAt();
    }
}

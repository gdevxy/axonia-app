package dev.axonia.broker.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies V81 against the connections that exist when it runs. Flyway has already run it at container start against an
 * empty table, so each test seeds its own pre-migration rows and replays the real script off the classpath.
 *
 * <p>
 * What the migration must do is narrow: give an administrator the list of records to publish, and change no routing on
 * the way. Every assertion below is therefore about a claim being present and <em>unverified</em>.
 */
class BackfillEmailDomainClaimsMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V81__backfill_sso_email_domain_claim.sql";

    private static final Instant TYPED_AT = Instant.parse("2026-01-15T09:30:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EmailDomainClaimRepository claims;

    @Test
    void everyTypedDomainBecomesAnUnverifiedClaim() throws IOException {

        // given - two connections in one Organization, one domain shared between them, one typed in mixed case
        seedConnection("backfill-org", "one", "acme.example,ACME.Corp");
        seedConnection("backfill-org", "two", "acme.example");

        runMigration();

        assertThat(claims.findByOrganizationIdOrderByDomain("backfill-org"))
                .extracting(EmailDomainClaimEntity::getDomain).containsExactly("acme.corp", "acme.example");
        assertThat(claims.findByOrganizationIdAndVerifiedAtNotNullOrderByDomain("backfill-org")).isEmpty();
    }

    @Test
    void aBackfilledClaimCarriesAPublishableTokenAndTheDateItWasTypedOn() throws IOException {

        // given
        seedConnection("backfill-token-org", "one", "acme.example");

        runMigration();

        var claim = claims.findByOrganizationIdAndDomain("backfill-token-org", "acme.example").orElseThrow();
        assertThat(claim.getToken()).matches("[0-9a-f]{32}");
        assertThat(claim.getVerifiedAt()).isNull();
        // from the connection, not from the clock: that is when the domain was actually typed
        assertThat(claim.getCreatedAt()).isEqualTo(TYPED_AT);
    }

    @Test
    void aStoredValueTheApplicationWouldRefuseIsLeftOut() throws IOException {

        // given - email_domains was free text before this workstream, and a claim whose record can never be published
        // is worse on the page than no claim at all
        seedConnection("backfill-junk-org", "one", "not a domain,localhost,-acme.example,,good.example");

        runMigration();

        assertThat(claims.findByOrganizationIdOrderByDomain("backfill-junk-org"))
                .extracting(EmailDomainClaimEntity::getDomain).containsExactly("good.example");
    }

    @Test
    void anExistingClaimIsLeftExactlyAsItWas() throws IOException {

        // given - a domain already proved must not be reset to unverified, nor have its published token rotated
        seedConnection("backfill-existing-org", "one", "acme.example");
        var existing = claims.save(EmailDomainClaimEntity.builder().organizationId("backfill-existing-org")
                .domain("acme.example").token("0123456789abcdef0123456789abcdef").verifiedAt(TYPED_AT).build());

        runMigration();
        runMigration();

        var actual = claims.findByOrganizationIdAndDomain("backfill-existing-org", "acme.example").orElseThrow();
        assertThat(actual.getId()).isEqualTo(existing.getId());
        assertThat(actual.getToken()).isEqualTo("0123456789abcdef0123456789abcdef");
        assertThat(actual.getVerifiedAt()).isEqualTo(TYPED_AT);
        assertThat(claims.countByOrganizationId("backfill-existing-org")).isEqualTo(1);
    }

    @Test
    void aDomainWithAnOverLongLabelIsLeftOut() throws IOException {

        // given - CreateSsoConnectionRequest bounds the whole value at 253 characters and nothing else, so a 64
        // character label is reachable and is refused by EmailDomainClaims.validated. Backfilled it would render on
        // the settings page as a claim whose Check DNS and Remove both answer 400: a row nobody can clear.
        var overLongLabel = "a".repeat(64);
        seedConnection("backfill-label-org", "one", overLongLabel + ".example,good.example");

        runMigration();

        assertThat(claims.findByOrganizationIdOrderByDomain("backfill-label-org"))
                .extracting(EmailDomainClaimEntity::getDomain).containsExactly("good.example");
    }

    @Test
    void aLabelOfExactlyTheLongestLegalLengthIsKept() throws IOException {

        // given - the bound is 63, so 63 has to survive it: a filter that also dropped the legal maximum would be
        // hiding real domains from their owners
        var longestLegalLabel = "a".repeat(63);
        seedConnection("backfill-63-org", "one", longestLegalLabel + ".example");

        runMigration();

        assertThat(claims.findByOrganizationIdOrderByDomain("backfill-63-org"))
                .extracting(EmailDomainClaimEntity::getDomain).containsExactly(longestLegalLabel + ".example");
    }

    @Test
    void aConnectionWithNoDomainsContributesNothing() throws IOException {

        // given
        seedConnection("backfill-empty-org", "one", "");

        runMigration();

        assertThat(claims.findByOrganizationIdOrderByDomain("backfill-empty-org")).isEmpty();
    }

    private void seedConnection(String organizationId, String alias, String emailDomains) {

        jdbc.update(
                "INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                        + "health, provider, keycloak_idp_alias, created_at, updated_at, version) "
                        + "VALUES (:org, 'OIDC', 'Backfill', 'ENABLED', :domains, 'UNKNOWN', 'GENERIC_OIDC', :alias, "
                        + ":typedAt, :typedAt, 0)",
                Map.of("org", organizationId, "domains", emailDomains, "alias", organizationId + "-" + alias, "typedAt",
                        Timestamp.from(TYPED_AT)));
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}

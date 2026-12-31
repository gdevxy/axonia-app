package dev.axonia.broker.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keycloak identity provider aliases are realm-global; axonia's uniqueness constraint was only per Organization. The
 * gap let one tenant's "Okta" land on another tenant's alias, and a connection named "Google" land on the realm's own
 * social broker. The Organization id in front of the slug closes both by construction.
 */
class SsoAliasesTest {

    @Test
    void anAliasIsNamespacedByTheOrganizationThatOwnsIt() {

        assertThat(SsoAliases.forNewConnection("acme", "Okta")).matches("acme-okta-[0-9a-f]{8}");
    }

    @Test
    void twoOrganizationsNamingTheSameProviderGetDifferentAliases() {

        assertThat(SsoAliases.forNewConnection("acme", "Okta"))
                .isNotEqualTo(SsoAliases.forNewConnection("globex", "Okta"));
    }

    /** The realm's own social brokers are unreachable once every tenant alias carries a prefix. */
    @Test
    void aConnectionNamedGoogleCannotProduceTheRealmSocialBrokerAlias() {

        assertThat(SsoAliases.forNewConnection("acme", "Google")).startsWith("acme-google-");
    }

    @Test
    void twoConnectionsOfTheSameNameNeverShareAnAlias() {

        assertThat(SsoAliases.forNewConnection("acme", "Okta"))
                .isNotEqualTo(SsoAliases.forNewConnection("acme", "Okta"));
    }

    @Test
    void aNameCutAtAHyphenDoesNotReachTheDerivedNamespace() {

        assertThat(SsoAliases.forNewConnection("o".repeat(188), "a b")).doesNotContain("--");
    }

    @Test
    void aDisplayNameThatSlugifiesToNothingStillProducesAUsableAlias() {

        assertThat(SsoAliases.forNewConnection("acme", "***")).startsWith("acme-sso-")
                .hasSizeGreaterThan("acme-sso-".length());
    }

    /** Keycloak stores the alias in a 255-char column and puts it in a URL path; a long display name is truncated. */
    @Test
    void aVeryLongDisplayNameIsTruncatedRatherThanRejected() {

        assertThat(SsoAliases.forNewConnection("acme", "x".repeat(300))).hasSizeLessThanOrEqualTo(200);
    }

    /**
     * Truncating the whole {@code organizationId + "-" + slug} concatenation would be able to cut the hyphen itself,
     * and an Organization id at or past the 200-char cap leaves no slug budget at all - the naive fix of shrinking only
     * the slug then goes negative and throws. Below 200 the whole-concatenation cap and the slug-only cap produce
     * byte-identical output, so this has to reach the cap itself to actually distinguish the implementations: an
     * Organization id shorter than 200 passes under every one of these, discriminating or not. The
     * {@code organization_id} column is a free-form {@code varchar(255)} (only today's ULID generator keeps it well
     * under 200), so this length is not hypothetical.
     */
    @Test
    void anOrganizationIdAtTheLengthCapStillKeepsItsFullPrefixAndHyphen() {

        var organizationId = "o".repeat(200);

        var alias = SsoAliases.forNewConnection(organizationId, "x".repeat(300));

        assertThat(alias).startsWith(organizationId + "-");
    }

    /**
     * A naive slug that collapses every run of non-alphanumeric characters to one hyphen - fine for a display name,
     * where a collision is merely cosmetic - would make {@code abc.def.com} and {@code abc-def.com} derive the same
     * alias. Two different domains landing on one Keycloak alias is not cosmetic: the second write repoints the first
     * domain's {@code federated_identity} rows at whichever domain wrote last.
     */
    @Test
    void aDomainWithALiteralHyphenDerivesADifferentAliasThanTheEquivalentDotRun() {

        var withHyphen = SsoAliases.forDomain("org1", "org1-acme", "abc-def.com");
        var withoutHyphen = SsoAliases.forDomain("org1", "org1-acme", "abc.def.com");

        assertThat(withHyphen).isNotEqualTo(withoutHyphen);
    }

    /** Keycloak stores the alias in a 255-char column and puts it in a URL path; a long domain is truncated. */
    @Test
    void aVeryLongDomainIsTruncatedRatherThanRejected() {

        assertThat(SsoAliases.forDomain("acme", "acme-okta", "x".repeat(300))).hasSizeLessThanOrEqualTo(200);
    }

    /**
     * Mirrors {@link #anOrganizationIdAtTheLengthCapStillKeepsItsFullPrefixAndHyphen}: an unbounded domain suffix
     * pushed the alias past the {@code varchar(255)} column for an ordinary long domain name, not just the
     * organization-id-at-the-cap edge case above. The base alias's own Organization prefix must still survive.
     */
    @Test
    void anOrganizationIdAtTheLengthCapStillKeepsItsFullPrefixWithAVeryLongDomain() {

        var organizationId = "o".repeat(200);
        var baseAlias = organizationId + "-x";

        var alias = SsoAliases.forDomain(organizationId, baseAlias, "y".repeat(300));

        assertThat(alias).startsWith(organizationId);
    }

    /**
     * The exact collision that reopened inside an organization what the Organization prefix had closed between them.
     * Connection {@code Okta} adding the domain {@code two.inc} derived, byte for byte, the alias a sibling connection
     * named {@code Okta Two Inc} was created under - and the upsert then PUT the sibling's issuer, client id and
     * certificate over with this connection's, while the sibling's members kept their {@code federated_identity} rows
     * and started authenticating against the wrong identity provider.
     */
    @Test
    void addingADomainNeverDerivesTheAliasASiblingConnectionWasCreatedUnder() {

        var sibling = SsoAliases.forNewConnection("org1", "Okta Two Inc");

        var derived = SsoAliases.forDomain("org1", SsoAliases.forNewConnection("org1", "Okta"), "two.inc");

        assertThat(derived).isNotEqualTo(sibling);
    }

    /**
     * The general property behind the case above, which is what makes the collision impossible rather than merely
     * absent for one display name: a doubled hyphen separates a derived alias from its base, and no display name can
     * put one into a base alias, because {@code slug} collapses every run of non-alphanumeric characters to a single
     * hyphen and strips the ends, and an Organization id carries no hyphen at all.
     */
    @Test
    void noDisplayNameCanProduceAnAliasInTheDerivedNamespace() {

        var displayNames = List.of("Okta", "Okta Two Inc", "okta--two", "Okta - Two . Inc", "   ", "OKTA_TWO.INC",
                "-okta-", "Ökta  Two   Inc", "two.inc", "a", "acme.co.uk", "x".repeat(300));
        var domains = List.of("two.inc", "acme.co.uk", "abc-def.com", "a.b.c.example");

        var baseAliases = displayNames.stream().map(name -> SsoAliases.forNewConnection("org1", name)).toList();
        var derivedAliases = baseAliases.stream()
                .flatMap(base -> domains.stream().map(domain -> SsoAliases.forDomain("org1", base, domain))).toList();

        assertThat(baseAliases).allSatisfy(alias -> assertThat(alias).doesNotContain("--"));
        assertThat(derivedAliases).allSatisfy(alias -> assertThat(alias).contains("--"));
        assertThat(derivedAliases).doesNotContainAnyElementsOf(baseAliases);
    }
}

package dev.axonia.broker.domain;

import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The realm-global name a brokered connection takes inside Keycloak.
 *
 * <p>
 * Keycloak identity provider aliases are unique across the whole realm; axonia's own uniqueness constraint is per
 * {@code (organization_id, alias)}. For as long as the alias was the slugified display name, those two facts disagreed:
 * a second tenant provisioning a connection named "Okta" produced an alias another tenant already held, the broker
 * adapter saw it existed and PUT the newcomer's issuer, client and certificate over the incumbent's. The incumbent's
 * users kept their {@code federated_identity} links on that alias, so the newcomer's IdP could then assert a subject
 * belonging to the incumbent and be signed in as them. Named "Google", the same path took over the realm's social
 * broker for every tenant at once, and the newcomer's later delete removed it outright.
 *
 * <p>
 * Prefixing with the Organization id makes the collision impossible rather than detected: no two Organizations can
 * produce the same alias, and no tenant alias can equal a realm-level one such as {@code google} or {@code github},
 * because every tenant alias carries a prefix and a hyphen that those do not. The no-collision guarantee relies on
 * Organization ids being hyphen-free fixed-length ULIDs (see {@code UlidOrganizationIdGenerator}), plus the seeded
 * {@code default}; a future id shape that could contain a hyphen would let two different Organization ids produce the
 * same prefix and reopen the cross-tenant collision this class exists to close.
 *
 * <p>
 * Applies to new connections only. An existing row keeps the alias it was created with: renaming a Keycloak alias
 * orphans every {@code federated_identity} link hanging off it, which would sign every existing user of that connection
 * out for good. A second Organization cannot write over such a bare alias either: the broker adapter refuses an alias
 * the caller does not own.
 */
public final class SsoAliases {

    /**
     * Keycloak puts the alias in a URL path segment; 200 caps the total length. The Organization id and its trailing
     * hyphen are never trimmed to make room - only the slug budget shrinks, down to nothing for an Organization id at
     * or past the cap, so the prefix always survives intact even though the alias as a whole can then exceed 200.
     */
    private static final int MAX_LENGTH = 200;

    /**
     * What separates a connection's base alias from a derived domain suffix, and the whole reason a derived alias can
     * never collide with a base alias.
     *
     * <p>
     * {@link #slug} collapses every run of non-alphanumeric characters to a single hyphen and then strips a leading or
     * trailing one, and an Organization id carries no hyphen at all (see the class javadoc), so no alias
     * {@link #forNewConnection} can ever produce contains a doubled hyphen anywhere. Every alias {@link #forDomain}
     * produces contains one at a known position. The two namespaces are therefore disjoint by construction.
     *
     * <p>
     * That is not decoration. Without it, connection {@code Okta} in an organization also holding a connection named
     * {@code Okta Two Inc} derives, for the domain {@code two.inc}, exactly the alias {@code Okta Two Inc} was created
     * under - and the write repoints that connection's users at this one's identity provider while their
     * {@code federated_identity} rows survive the swap. The Organization prefix closed that collision between
     * organizations; per-domain derivation reopened it inside one, and this closes it again.
     *
     * <p>
     * It cannot be confused with {@link #domainSlug}'s own doubled hyphen, which encodes a literal hyphen in the
     * domain. A validated DNS name never starts with a hyphen, so the suffix never starts with one, and the marker is
     * always the first doubled hyphen in the alias - which makes the split back into base and domain unambiguous.
     */
    private static final String DERIVED_MARKER = "--";

    private static final int UNIQUE_LENGTH = 8;

    private SsoAliases() {
    }

    /**
     * The alias a connection created now takes: the owning Organization, the slugified display name, and a random part,
     * so what a deleted connection left behind under its alias never becomes the next one's.
     */
    public static String forNewConnection(String organizationId, String displayName) {

        var unique = UUID.randomUUID().toString().substring(0, UNIQUE_LENGTH);
        var maxSlugLength = Math.max(0, MAX_LENGTH - organizationId.length() - UNIQUE_LENGTH - 2);
        return Stream.of(organizationId, trimmed(truncate(slug(displayName), maxSlugLength)), unique)
                .filter(part -> !part.isEmpty()).collect(Collectors.joining("-"));
    }

    /**
     * The alias a domain other than the connection's first takes: the connection's base alias, the
     * {@link #DERIVED_MARKER}, then the escaped domain. The base alias itself is never recomputed here - it is passed
     * in verbatim and kept intact up to {@code maxBaseLength}, for the same reason {@link #forNewConnection} keeps the
     * Organization prefix intact: an alias is permanent once {@code federated_identity} rows hang off it, so the base
     * alias's own Organization prefix must survive truncation exactly as it did when the connection was created.
     *
     * <p>
     * The marker is what keeps the result out of the namespace {@link #forNewConnection} draws from, so no connection
     * can ever derive an alias another connection was created under. See {@link #DERIVED_MARKER}.
     *
     * <p>
     * Two passes of {@code truncate} bound the result to {@link #MAX_LENGTH}, same as {@link #forNewConnection}: the
     * first shrinks the base alias no further than {@code organizationId}'s own length, exactly as {@code
     * forNewConnection} never trims the prefix; the second then shrinks the domain suffix to whatever budget is left. A
     * long domain (the column allows up to 253 characters, doubled by {@link #domainSlug} in the worst case) can
     * therefore never push the result past {@code MAX_LENGTH} the way a single unbounded suffix could. The marker
     * itself is never truncated: a bounded alias that had lost it would land back in the base-alias namespace.
     *
     * <p>
     * Distinct domains derive distinct aliases while the result fits, which is what {@link #domainSlug}'s escaping
     * buys. Truncation is where that stops: once a domain slug consumes the whole budget the base alias is cut back to
     * the Organization id, and two domains whose slugs agree on the first {@code MAX_LENGTH - organizationId.length() -
     * 2} characters then derive one alias. That takes a domain of nearly the 253-character maximum, and no per-domain
     * discriminator is reserved to rule it out, because both outcomes are already contained rather than silent-and-
     * wrong: within one connection {@code ProviderWrite.plannedFor} collapses the pair to a single provider, so the
     * second domain is simply not routed; across connections the broker adapter's per-alias ownership check refuses the
     * write outright. Reserving budget would change the shape of every derived alias to make a bounded, already-safe
     * case impossible instead of harmless.
     */
    public static String forDomain(String organizationId, String baseAlias, String domain) {

        var idealSuffix = DERIVED_MARKER + domainSlug(domain);
        var maxBaseLength = Math.max(organizationId.length(), MAX_LENGTH - idealSuffix.length());
        var truncatedBase = truncate(baseAlias, maxBaseLength);
        var maxSuffixLength = Math.max(DERIVED_MARKER.length(), MAX_LENGTH - truncatedBase.length());
        var suffix = DERIVED_MARKER + truncate(domainSlug(domain), maxSuffixLength - DERIVED_MARKER.length());
        return truncatedBase + suffix;
    }

    private static String slug(String displayName) {

        var slug = trimmed(displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-"));
        return slug.isEmpty() ? "sso" : slug;
    }

    private static String trimmed(String slug) {
        return slug.replaceAll("^-|-$", "");
    }

    /**
     * Escapes rather than collapses, unlike {@link #slug}: two distinct domains must never derive the same alias, or
     * the second write silently repoints the first domain's {@code federated_identity} rows at a different provider
     * (see the class javadoc). Collapsing every run of non-alphanumeric characters to one hyphen - what {@link #slug}
     * does for a display name, where a collision is merely cosmetic - loses the distinction between a literal hyphen
     * and a label separator: {@code abc.def.com} and {@code abc-def.com} would both collapse to {@code abc-def-com}.
     *
     * <p>
     * Instead each literal hyphen is doubled and each dot becomes a single hyphen, so a run of {@code n} hyphens in the
     * output can only have come from a dot ({@code n == 1}) or from {@code n / 2} literal hyphens ({@code n} even) -
     * never both, which is what makes the mapping injective. That requires the input to already be a validated DNS
     * name, as {@code EmailDomainClaims.isDomain} enforces before a domain ever reaches a {@code sso_connection_domain}
     * row: labels separated by single dots (no empty labels, so dots never run together), and no label starting or
     * ending with a hyphen (so a hyphen never sits next to a dot). Applied to an unvalidated string - two dots in a
     * row, or a hyphen touching a dot - the mapping stops being injective.
     */
    private static String domainSlug(String domain) {

        return domain.toLowerCase(Locale.ROOT).replace("-", "--").replace(".", "-");
    }

    private static String truncate(String slug, int maxLength) {

        return slug.length() <= maxLength ? slug : slug.substring(0, maxLength);
    }
}

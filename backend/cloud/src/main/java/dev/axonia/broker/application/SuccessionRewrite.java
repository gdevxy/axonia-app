package dev.axonia.broker.application;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Which address a customer's declared succession says an arriving one used to be.
 *
 * <p>
 * The backend twin of {@code dev.axonia.keycloak.linking.SuccessionMatch#addressToLookFor}. <strong>Two copies exist on
 * purpose.</strong> That one runs inside Keycloak, on the Java the server ships, and reads the rewrite off the arriving
 * identity provider's configuration; this one runs in Spring and reads it off {@code sso_connection_domain}. Neither
 * process can load the other's classes, so the rule is stated twice.
 *
 * <p>
 * <strong>Nothing proves the two against each other.</strong> {@code AliasLinkingProbeTest} is a backend test, but it
 * reaches {@code SuccessionMatch} only through a live Keycloak container with the extension jar deployed - the
 * authenticator is never on this module's classpath, which is why that class spells its configuration keys as literals
 * rather than importing them. So no test loads both, and none can. The agreement is this javadoc and the two test
 * classes read side by side, which is exactly why the differences below are enumerated rather than summarised. Change
 * one copy and you are changing a rule the other still states.
 *
 * <p>
 * <strong>Difference 1 - what an unjudgeable address does. Narrower here.</strong> {@code SuccessionMatch} needs no
 * domain at all when the arriving provider declares no rewrite, so it answers with a login name carrying no {@code @}
 * unchanged; here the domain is the key the rewrite is looked up under, so an address with no domain - or with nothing
 * on one side of the {@code @} - cannot be judged and yields empty. That direction fails closed: an unjudgeable address
 * is provisioned as a new person, never adopted onto somebody else's row.
 *
 * <p>
 * <strong>Which addresses a declared rewrite applies to is not a difference.</strong> Both sides apply it only to
 * addresses on the domain it was declared for: here because the map is keyed by that domain, and there because the
 * arriving address's domain must be one its Organization routes to the arriving alias. {@code SuccessionMatch} applied
 * it to whatever domain the arriving address carried until 2026-09-11, which let an upstream assert an address on a
 * second, unrenamed domain of the same connection and have the first domain's rewrite applied to it. Named because this
 * enumeration is the only thing holding the two copies together, and an axis that has been closed is worth as much here
 * as one that is open.
 *
 * <p>
 * <strong>Difference 2 - what the rule is scoped to. Wider here, and it is the one that matters.</strong>
 * {@code SuccessionMatch} reads the rewrite off the arriving provider's own configuration, so it is scoped to a single
 * alias and every other alias in the realm is refused outright. This is handed a map keyed by <em>domain</em>,
 * assembled across the whole Organization, and {@code DeclaredSuccessionAddresses} answers as soon as <em>any</em>
 * connection of that Organization has an open succession. Concretely: while a succession is open on one connection, a
 * SCIM push at an address on an unrelated connection - a domain nobody declared a rewrite for - takes the
 * unchanged-address arm, and if a member already holds that address their row is <em>adopted</em>, its
 * {@code externalId}, display name and org units overwritten, where before it answered a {@code uniqueness} conflict.
 *
 * <p>
 * <strong>That breadth is deliberate, not inherent, and it could be narrowed.</strong> A SCIM push carries no alias,
 * but the domain is a sufficient key on its own: {@code sso_connection_domain} rows carry {@code sso_connection_id},
 * and {@code DeclaredSuccessionAddresses.rewritesOf} already walks exactly those rows filtered to the open successors.
 * Scoping adoption to addresses whose domain belongs to one of those connections would close it, with no alias needed.
 * It is not done because it is a behaviour change rather than a correction, and because the unchanged-address arm has
 * to survive it: a customer may replace the provider without moving anybody's address, and those members are as much
 * within the succession as the renamed ones. Recorded here as a known, chosen breadth so that nobody later reads it as
 * a constraint. The bound on it meanwhile is the window: it stops the day the succession closes.
 */
public final class SuccessionRewrite {

    private SuccessionRewrite() {
    }

    /**
     * The address a returning member would be holding, or empty when this one cannot be judged.
     *
     * <p>
     * An address whose domain nobody declared a rewrite for comes back unchanged rather than empty: a customer may
     * replace the identity provider without moving anybody's address, and those members are exactly as much within the
     * succession as the renamed ones. Deciding whether a succession is open at all is the caller's, not this method's.
     *
     * @param arriving
     *            the address the directory pushed
     * @param rewrites
     *            each of the Organization's currently rewritten domains mapped to the predecessor domain its addresses
     *            came from
     */
    public static Optional<String> candidateAddress(String arriving, Map<String, String> rewrites) {

        if (arriving == null || arriving.isBlank()) {
            return Optional.empty();
        }
        var address = arriving.trim().toLowerCase(Locale.ROOT);
        var at = address.lastIndexOf('@');
        if (at <= 0 || at == address.length() - 1) {
            return Optional.empty();
        }
        var rewriteTo = rewriteOf(rewrites, address.substring(at + 1));
        if (rewriteTo == null) {
            return Optional.of(address);
        }
        return Optional.of(address.substring(0, at + 1) + rewriteTo.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Case-insensitive on the declared side too. The rows are normalised on the way in, so this only ever matters for a
     * caller assembling the map some other way, and a lookup that silently depended on that normalisation is the kind
     * that stops matching the moment somebody adds one.
     */
    private static String rewriteOf(Map<String, String> rewrites, String domain) {

        for (var declared : rewrites.entrySet()) {
            if (domain.equalsIgnoreCase(declared.getKey().trim())) {
                var to = declared.getValue();
                return to == null || to.isBlank() ? null : to;
            }
        }
        return null;
    }
}

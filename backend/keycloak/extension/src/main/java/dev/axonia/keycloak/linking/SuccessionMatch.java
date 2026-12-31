package dev.axonia.keycloak.linking;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Whether an arriving brokered identity falls under a customer's declared connection succession, and if so which
 * address to go looking for.
 *
 * <p>
 * A customer replaces their identity provider and rewrites everybody's address. The new provider issues subjects
 * nothing has seen, so {@link SiblingAliases} cannot help: there is no shared upstream subject to key on. What the
 * customer can state is the fact only they know, that people arriving here used to arrive there, and on what basis
 * their addresses moved.
 *
 * <p>
 * <strong>Matching on an address is a relaxation, so it is time boxed.</strong> An address is not a credential, and
 * {@code AliasLinkingProbeTest} exists partly to prove nothing in the flow keys on one. This opens exactly that hole,
 * on exactly one connection, for exactly as long as the window a customer opened. A provider carrying no
 * {@link #SUCCEEDS_UNTIL_KEY}, or one whose window has passed, matches nobody - so the relaxation fails closed inside
 * the flow itself, without depending on the backend having got round to rewriting anything.
 *
 * <p>
 * <strong>The twin.</strong> {@code dev.axonia.identity.SuccessionRewrite} states the same rewrite rule in the Spring
 * application, for the SCIM push that never passes through this process. Neither process can load the other's classes,
 * so the rule is stated twice and nothing proves the two against each other; both javadocs therefore enumerate every
 * axis on which they deliberately differ, and there is exactly one. <strong>An address with no domain.</strong> This
 * one needs no domain when the arriving provider declares no rewrite, so it answers a login name carrying no {@code @}
 * unchanged; there the domain is the key the rewrite is looked up under, so such an address cannot be judged and yields
 * empty. Both directions fail closed: an unjudgeable address is provisioned as a new person, never adopted onto
 * somebody else's row. The rewrite itself is scoped the same way on both sides - it applies only to addresses on the
 * domain it was declared for, which here is a domain the arriving alias's Organization routes to that alias.
 *
 * <p>
 * A member is found where the predecessor's address was stored on the account, which takes a proven domain.
 *
 * <p>
 * Pure by design: everything Keycloak-shaped lives in {@code SuccessionLinkAuthenticator}, so this can be read, and
 * tested, as a plain statement about configuration.
 */
public final class SuccessionMatch {

    /** The predecessor connection's base alias, written by {@code KeycloakIdentityBrokerAdapter.completeConfig}. */
    public static final String SUCCEEDS_KEY = "axonia.succeeds";

    /** Which of the predecessor's domains this alias's addresses came from; absent when they did not change. */
    public static final String SUCCEEDS_DOMAIN_KEY = "axonia.succeeds.domain";

    /** When the window shuts, as an ISO-8601 instant. That instant is itself outside it. Absent means shut. */
    public static final String SUCCEEDS_UNTIL_KEY = "axonia.succeeds.until";

    private SuccessionMatch() {
    }

    /**
     * The address a returning member would be holding, or empty when this arrival falls under no open succession.
     *
     * <p>
     * A rewrite is declared per route - one alias, one domain - so it is applied to addresses on a domain routed to
     * that alias and to no others. An alias can be reached by an address on a different domain: Keycloak selects the
     * provider by the address a member <em>types</em>, through the Organization domain that routes to it, and the
     * upstream may then assert a different one. Rewriting that second address by the first one's rule would go looking
     * for a member the customer never said anything about. It comes back unchanged instead, which is the arm a customer
     * whose addresses did not move takes anyway, and which {@code SuccessionRewrite} takes for the same address.
     *
     * @param arrivingAddress
     *            the address the upstream asserted
     * @param arrivingConfig
     *            the arriving identity provider's config map
     * @param routedHere
     *            whether an email domain is routed to the arriving identity provider. Since Keycloak 26.8 that is a
     *            fact about the Organization's domain rather than a key on the provider, so the caller answers it
     * @param now
     *            the instant to judge the window against
     */
    public static Optional<String> addressToLookFor(String arrivingAddress, Map<String, String> arrivingConfig,
            Predicate<String> routedHere, Instant now) {

        if (arrivingAddress == null || arrivingAddress.isBlank() || !isOpen(arrivingConfig, now)) {
            return Optional.empty();
        }
        var address = arrivingAddress.trim().toLowerCase(Locale.ROOT);
        var rewriteTo = value(arrivingConfig, SUCCEEDS_DOMAIN_KEY);
        if (rewriteTo == null) {
            return Optional.of(address);
        }
        var at = address.lastIndexOf('@');
        if (at <= 0 || at == address.length() - 1) {
            return Optional.empty();
        }
        if (!routedHere.test(address.substring(at + 1))) {
            return Optional.of(address);
        }
        return Optional.of(address.substring(0, at + 1) + rewriteTo.trim().toLowerCase(Locale.ROOT));
    }

    /** The connection this arriving provider succeeds, or null when it succeeds nothing. */
    public static String predecessorOf(Map<String, String> arrivingConfig) {

        return value(arrivingConfig, SUCCEEDS_KEY);
    }

    /** Every alias of the predecessor connection, in the iteration order of {@code connectionByAlias}. */
    public static List<String> predecessorAliases(String predecessorConnection, Map<String, String> connectionByAlias) {

        if (predecessorConnection == null || predecessorConnection.isBlank()) {
            return List.of();
        }
        var wanted = predecessorConnection.trim();
        return connectionByAlias.entrySet().stream().filter(entry -> wanted.equals(entry.getValue()))
                .map(Map.Entry::getKey).toList();
    }

    private static boolean isOpen(Map<String, String> arrivingConfig, Instant now) {

        if (value(arrivingConfig, SUCCEEDS_KEY) == null) {
            return false;
        }
        var until = value(arrivingConfig, SUCCEEDS_UNTIL_KEY);
        if (until == null) {
            return false;
        }
        try {
            return now.isBefore(Instant.parse(until.trim()));
        } catch (DateTimeParseException ex) {
            // A window nobody can read is a window that is shut. Never fall back to open.
            return false;
        }
    }

    private static String value(Map<String, String> config, String key) {

        if (config == null) {
            return null;
        }
        var found = config.get(key);
        return found == null || found.isBlank() ? null : found;
    }
}

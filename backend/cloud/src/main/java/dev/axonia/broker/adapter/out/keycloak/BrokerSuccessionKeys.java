package dev.axonia.broker.adapter.out.keycloak;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;

/**
 * The three configuration keys a connection succession puts on a Keycloak identity provider: what to write, and what to
 * assert about what was written.
 *
 * <p>
 * Read inside the Keycloak process by {@code dev.axonia.keycloak.linking.SuccessionMatch}, which declares the same
 * three literals for the same reason {@link KeycloakIdentityBrokerAdapter#CONNECTION_KEY} is duplicated: this
 * application must not depend on the extension jar, nor the extension on this application. A typo is therefore a silent
 * no-op in production rather than a compile error, which is what asserting every one of them here is for.
 *
 * <p>
 * The window travels in the provider configuration because the authenticator runs inside Keycloak and cannot reach this
 * database. A window that has lapsed therefore stops matching inside the flow itself, with no write from here.
 *
 * <p>
 * Its own class rather than more methods on {@link KeycloakIdentityBrokerAdapter} and {@link BrokerConfigAssertions},
 * which is the shape this module already uses for a rule that both a write and a check have to agree on: both of those
 * classes sit on PMD's class-level complexity ceiling, and the write and the assertion belong beside each other anyway.
 */
final class BrokerSuccessionKeys {

    /** The predecessor connection's base alias. */
    static final String SUCCEEDS_KEY = "axonia.succeeds";

    /** Which of the predecessor's domains this provider's addresses came from; absent when they did not change. */
    static final String SUCCEEDS_DOMAIN_KEY = "axonia.succeeds.domain";

    /** When the window shuts, as an ISO-8601 instant. Absent means shut. */
    static final String SUCCEEDS_UNTIL_KEY = "axonia.succeeds.until";

    private static final List<String> ALL = List.of(SUCCEEDS_KEY, SUCCEEDS_UNTIL_KEY, SUCCEEDS_DOMAIN_KEY);

    private BrokerSuccessionKeys() {
    }

    /**
     * What a provider should carry, and an empty map when the connection is under no succession.
     *
     * <p>
     * One place rather than two, because both broker writes must agree on it exactly: a full save composes a provider
     * from the caller's configuration and would otherwise drop the keys, while a credential-less save reads the stored
     * configuration back and would otherwise leave a closed window standing. What each path does with an empty answer
     * differs - one never wrote the keys, the other has to remove them - and that difference stays where it belongs.
     *
     * <p>
     * Both halves of the declaration are required. A predecessor with no window is a relaxation with no end, which the
     * authenticator refuses to open anyway, so it is never written.
     */
    static Map<String, String> of(String succeedsBaseAlias, Instant successionUntil, String succeededDomain) {

        if (succeedsBaseAlias == null || successionUntil == null) {
            return Map.of();
        }
        var keys = new LinkedHashMap<String, String>();
        keys.put(SUCCEEDS_KEY, succeedsBaseAlias);
        keys.put(SUCCEEDS_UNTIL_KEY, successionUntil.toString());
        if (succeededDomain != null) {
            keys.put(SUCCEEDS_DOMAIN_KEY, succeededDomain);
        }
        return keys;
    }

    /**
     * Takes every succession key off a configuration, so that {@link #of} decides them all over again.
     *
     * <p>
     * Both write paths call it, and the one that composes a provider from the caller's own map calls it for a reason
     * that is not obvious: it is safe there today only because {@code SsoProviderConfigMapper.toBrokerConfig} builds a
     * closed allow-list out of typed request fields, so no succession key can already be sitting in what the caller
     * supplied. Removing first says so here rather than resting on a property of a distant class.
     *
     * <p>
     * One method over {@code Map<String, ?>} rather than an overload per value type: the two callers hold a
     * {@code Map<String, String>} and a {@code Map<String, Object>}, and two overloads would erase to the same
     * signature.
     */
    static void removeFrom(Map<String, ?> config) {

        ALL.forEach(config::remove);
    }

    /**
     * The succession keys on a provider must say exactly what the connection's row says.
     *
     * <p>
     * A connection whose row declares a succession and whose provider does not would silently stop recognising
     * returning members, which is the whole feature failing quietly. A provider declaring a succession the row has
     * closed would go on matching an arrival on an address after the customer ended the window: the relaxation
     * outliving the decision that authorised it. The second is the dangerous direction, and it is why this rule exists
     * rather than only the first.
     *
     * <p>
     * The address rewrite is asserted per provider rather than per connection, because it is a fact about one route - a
     * connection may carry a domain whose addresses moved beside one whose addresses did not.
     */
    static ConnectionCheck consistent(BrokerVerification v, Map<String, String> config) {

        var expectedPredecessor = v.spec().succeedsBaseAlias();
        var expectedUntil = v.spec().successionUntil();
        if (expectedPredecessor == null || expectedUntil == null) {
            return noneDeclared(v, config);
        }
        var outcome = BrokerConfigAssertions.firstViolation(List.of(
                () -> BrokerConfigAssertions.requireConfig(v, config, SUCCEEDS_KEY, expectedPredecessor),
                () -> BrokerConfigAssertions.requireConfig(v, config, SUCCEEDS_UNTIL_KEY, expectedUntil.toString()),
                () -> succeededDomainMatches(v, config)));
        return outcome.healthy() ? null : outcome;
    }

    /** Every one of the three, so a rewrite left behind is caught as loudly as a window left behind. */
    private static ConnectionCheck noneDeclared(BrokerVerification v, Map<String, String> config) {

        for (var key : ALL) {
            var violation = requireAbsent(v, config, key);
            if (violation != null) {
                return violation;
            }
        }
        return null;
    }

    private static ConnectionCheck succeededDomainMatches(BrokerVerification v, Map<String, String> config) {

        var expected = v.write().succeededDomain();
        if (expected == null) {
            return requireAbsent(v, config, SUCCEEDS_DOMAIN_KEY);
        }
        return BrokerConfigAssertions.requireConfig(v, config, SUCCEEDS_DOMAIN_KEY, expected);
    }

    private static ConnectionCheck requireAbsent(BrokerVerification v, Map<String, String> config, String key) {

        var actual = config.get(key);
        if (actual == null) {
            return null;
        }
        return ConnectionCheck
                .unhealthy("identity provider " + v.alias() + " config " + key + " is " + actual + ", expected none");
    }
}

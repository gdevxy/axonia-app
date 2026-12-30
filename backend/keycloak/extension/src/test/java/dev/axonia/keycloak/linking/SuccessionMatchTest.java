package dev.axonia.keycloak.linking;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SuccessionMatchTest {

    private static final Instant NOW = Instant.parse("2026-09-10T12:00:00Z");
    private static final String OPEN = "2026-12-01T00:00:00Z";
    private static final String LAPSED = "2026-09-01T00:00:00Z";
    private static final Predicate<String> NOTHING_ROUTED = domain -> false;

    @Test
    void anArrivalWithNoSuccessionLooksForNobody() {

        assertThat(SuccessionMatch.addressToLookFor("ada@new.ch", Map.of("axonia.connection", "acme-entra"),
                NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aSuccessionWithNoRewriteLooksForTheArrivingAddress() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW))
                .contains("ada@acme.ch");
    }

    @Test
    void aDeclaredRewriteSwapsTheDomain() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "old.ch", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada@new.ch", config, routes("new.ch"), NOW))
                .contains("ada@old.ch");
    }

    @Test
    void theRewriteIsCaseInsensitiveAndNormalisesTheResult() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "Old.CH", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("Ada@NEW.ch", config, routes("new.ch"), NOW))
                .contains("ada@old.ch");
    }

    /**
     * The reachable case, and the reason this check exists. A successor routes two domains, only one of which was
     * renamed. A member types an address on the renamed one, so Keycloak selects that alias through the Organization
     * domain routed to it, and the upstream then asserts their real address on the other. Applying the first domain's
     * rewrite to it would go looking for a member the customer never said anything about, and clause 2 would only bound
     * the damage to one customer rather than prevent it.
     */
    @Test
    void aRewriteIsNotAppliedToAnAddressOnAnotherDomain() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "olda.ch", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("bob@b.ch", config, routes("a.ch"), NOW)).contains("bob@b.ch");
    }

    /** A rewrite is written per route, so an alias with no route has nothing to apply it to. */
    @Test
    void aRewriteOnAnAliasRoutingNoDomainIsNotApplied() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "old.ch", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada@new.ch", config, NOTHING_ROUTED, NOW)).contains("ada@new.ch");
    }

    @Test
    void aLapsedWindowLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                LAPSED);

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    /**
     * The declared instant is the moment the window is already shut, not the last moment it is open. Pinned because
     * relaxing {@code isBefore} to {@code !isAfter} would leave every other test here green while quietly granting
     * every customer one more instant of address matching.
     */
    @Test
    void aWindowEndingExactlyNowLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                NOW.toString());

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aWindowWithNoEndLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta");

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void anUnparseableEndLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                "whenever");

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void anAddressWithNoDomainLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "old.ch", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aBlankArrivingAddressLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                OPEN);

        assertThat(SuccessionMatch.addressToLookFor("  ", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aNullArrivingAddressLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.until",
                OPEN);

        assertThat(SuccessionMatch.addressToLookFor(null, config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aNullArrivingConfigLooksForNobody() {

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", null, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void anAddressEndingInTheAtSignLooksForNobody() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "old.ch", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada@", config, NOTHING_ROUTED, NOW)).isEmpty();
    }

    @Test
    void aBlankRewriteDomainIsTreatedAsNoRewrite() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta", "axonia.succeeds.domain",
                "", "axonia.succeeds.until", OPEN);

        assertThat(SuccessionMatch.addressToLookFor("ada@acme.ch", config, NOTHING_ROUTED, NOW))
                .contains("ada@acme.ch");
    }

    @Test
    void thePredecessorIsTheConnectionTheArrivingProviderNames() {

        var config = Map.of("axonia.connection", "acme-entra", "axonia.succeeds", "acme-okta");

        assertThat(SuccessionMatch.predecessorOf(config)).isEqualTo("acme-okta");
    }

    @Test
    void aProviderSucceedingNothingHasNoPredecessor() {

        assertThat(SuccessionMatch.predecessorOf(Map.of("axonia.connection", "acme-entra"))).isNull();
        assertThat(SuccessionMatch.predecessorOf(Map.of("axonia.succeeds", "  "))).isNull();
        assertThat(SuccessionMatch.predecessorOf(null)).isNull();
    }

    @Test
    void thePredecessorAliasesAreEveryAliasNamingThatConnection() {

        var realm = new LinkedHashMap<String, String>();
        realm.put("acme-okta", "acme-okta");
        realm.put("acme-okta--acme-co-uk", "acme-okta");
        realm.put("acme-entra", "acme-entra");

        assertThat(SuccessionMatch.predecessorAliases("acme-okta", realm)).containsExactly("acme-okta",
                "acme-okta--acme-co-uk");
    }

    @Test
    void anUnknownPredecessorHasNoAliases() {

        assertThat(SuccessionMatch.predecessorAliases("gone", Map.of("acme-entra", "acme-entra"))).isEmpty();
    }

    @Test
    void aNullPredecessorHasNoAliases() {

        assertThat(SuccessionMatch.predecessorAliases(null, Map.of("acme-entra", "acme-entra"))).isEmpty();
    }

    @Test
    void aBlankPredecessorHasNoAliases() {

        assertThat(SuccessionMatch.predecessorAliases("  ", Map.of("acme-entra", "acme-entra"))).isEmpty();
    }

    @Test
    void theConfigKeysAreTheOnesTheAdapterWrites() {

        assertThat(SuccessionMatch.SUCCEEDS_KEY).isEqualTo("axonia.succeeds");
        assertThat(SuccessionMatch.SUCCEEDS_DOMAIN_KEY).isEqualTo("axonia.succeeds.domain");
        assertThat(SuccessionMatch.SUCCEEDS_UNTIL_KEY).isEqualTo("axonia.succeeds.until");
    }

    /** The arriving alias as its Organization routes it: exactly one domain. */
    private static Predicate<String> routes(String domain) {

        return domain::equals;
    }
}

package dev.axonia.broker.application.port.out;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Organization routing binds the Organization's {@link BrokerRoute#domain()} to {@link BrokerRoute#alias()}
 * unconditionally, on the premise that a route always carries a domain and an alias. These tests are what makes that
 * premise true by construction rather than by caller discipline.
 */
class BrokerRouteTest {

    @Test
    void rejectsANullDomain() {

        assertThatThrownBy(() -> new BrokerRoute(null, "acme-okta")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("domain");
    }

    @Test
    void rejectsABlankDomain() {

        assertThatThrownBy(() -> new BrokerRoute("   ", "acme-okta")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("domain");
    }

    @Test
    void rejectsANullAlias() {

        assertThatThrownBy(() -> new BrokerRoute("acme.example", null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("alias");
    }

    @Test
    void rejectsABlankAlias() {

        assertThatThrownBy(() -> new BrokerRoute("acme.example", "   ")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("alias");
    }

    @Test
    void acceptsANonBlankDomainAndAlias() {

        var route = new BrokerRoute("acme.example", "acme-okta");

        assertThat(route.domain()).isEqualTo("acme.example");
        assertThat(route.alias()).isEqualTo("acme-okta");
    }

    /**
     * A route nobody declared an address rewrite for genuinely has none, which is every route of every connection
     * outside a succession. Saying so here is what lets the rewrite be attached where the fact is read rather than
     * passed as a null through every caller that has nothing to state.
     */
    @Test
    void aRouteNamedByDomainAndAliasAloneSucceedsNoDomain() {

        assertThat(new BrokerRoute("acme.example", "acme-okta").succeededDomain()).isNull();
    }

    @Test
    void carriesTheDomainThisOnesAddressesCameFrom() {

        assertThat(new BrokerRoute("acme.example", "acme-okta", "old.example").succeededDomain())
                .isEqualTo("old.example");
    }
}

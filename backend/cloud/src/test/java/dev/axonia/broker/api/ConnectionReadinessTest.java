package dev.axonia.broker.api;

import java.util.List;

import org.junit.jupiter.api.Test;

import static dev.axonia.broker.api.ConnectionReadiness.LIVE;
import static dev.axonia.broker.api.ConnectionReadiness.NOT_REACHABLE;
import static dev.axonia.broker.api.ConnectionReadiness.REACHABLE_ROUTING_NOBODY;
import static dev.axonia.broker.api.ConnectionTestOutcome.FAILED;
import static dev.axonia.broker.api.ConnectionTestOutcome.PASSED;
import static org.assertj.core.api.Assertions.assertThat;

class ConnectionReadinessTest {

    @Test
    void anExplicitlyDisabledConnectionIsDisabledWhateverElseIsTrue() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.DISABLED, PASSED, List.of("acme.example")))
                .isEqualTo(ConnectionReadiness.DISABLED);
    }

    @Test
    void aFailedTestIsNotReachable() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.ENABLED, FAILED, List.of())).isEqualTo(NOT_REACHABLE);
    }

    @Test
    void anUntestedConnectionIsNotReachable() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.ENABLED, null, List.of())).isEqualTo(NOT_REACHABLE);
    }

    @Test
    void aPassingTestWithNoRoutedDomainIsReachableAndRoutingNobody() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.ENABLED, PASSED, List.of()))
                .isEqualTo(REACHABLE_ROUTING_NOBODY);
    }

    @Test
    void aPassingTestWithARoutedDomainIsLive() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.ENABLED, PASSED, List.of("acme.example")))
                .isEqualTo(LIVE);
    }

    /**
     * Pins the DRAFT decision: an untested draft is not reachable, exactly like an untested ENABLED connection - it is
     * not forced to {@code NOT_REACHABLE} by its status the way {@link SsoConnectionStatus#DISABLED} is, it lands there
     * because nothing has been exercised either.
     */
    @Test
    void anUntestedDraftConnectionIsNotReachable() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.DRAFT, null, List.of())).isEqualTo(NOT_REACHABLE);
    }

    /**
     * Pins the other half of the DRAFT decision: a DRAFT connection whose broker configuration still routes a domain -
     * left in place by a SAML draft save that never touched Keycloak - is reported LIVE rather than forced to
     * {@code NOT_REACHABLE}. Status alone does not override facts that were actually checked.
     */
    @Test
    void aDraftConnectionThatPassedAndIsStillRoutingIsLive() {

        assertThat(ConnectionReadiness.of(SsoConnectionStatus.DRAFT, PASSED, List.of("acme.example"))).isEqualTo(LIVE);
    }
}

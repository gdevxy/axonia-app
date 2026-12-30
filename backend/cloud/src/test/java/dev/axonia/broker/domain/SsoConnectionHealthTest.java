package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SsoConnectionHealthTest {

    /** A check that ran produced an answer, so neither outcome may land on UNKNOWN. */
    @Test
    void aCompletedCheckIsEitherHealthyOrUnhealthy() {

        assertThat(SsoConnectionHealth.ofCheck(true)).isEqualTo(SsoConnectionHealth.HEALTHY);
        assertThat(SsoConnectionHealth.ofCheck(false)).isEqualTo(SsoConnectionHealth.UNHEALTHY);
    }
}

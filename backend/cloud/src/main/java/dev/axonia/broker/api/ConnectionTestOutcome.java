package dev.axonia.broker.api;

import dev.axonia.broker.domain.SsoConnectionHealth;

/**
 * What the last brokered sign-in test through a connection said. Distinct from {@link SsoConnectionHealth}, which is
 * broker configuration consistency: a connection can be configured perfectly and still fail to sign anybody in.
 */
public enum ConnectionTestOutcome {

    PASSED, FAILED;

    /**
     * Parses a value read back from {@code sso_connection.last_test_outcome}. Null stays null rather than degrading to
     * a verdict: a connection nobody has tested has not failed, and the console has to be able to tell the two apart.
     */
    public static ConnectionTestOutcome storedOrNull(String storedName) {

        return storedName == null ? null : valueOf(storedName);
    }
}

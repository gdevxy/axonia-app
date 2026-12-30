package dev.axonia.broker.domain;

/**
 * Whether the identity broker is provisioned the way an SSO connection says it should be. A row that has never been
 * checked stores nothing, and reads as {@link #UNKNOWN} rather than as an absent verdict.
 */
public enum SsoConnectionHealth {

    HEALTHY, UNHEALTHY, UNKNOWN;

    /**
     * The verdict a completed broker check amounts to. {@link #UNKNOWN} is deliberately unreachable from here: a check
     * that ran produced an answer, and only a connection nothing has ever asked about is unknown.
     */
    public static SsoConnectionHealth ofCheck(boolean healthy) {

        return healthy ? HEALTHY : UNHEALTHY;
    }
}

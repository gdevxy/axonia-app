package dev.axonia.broker.domain;

import java.time.Instant;

import lombok.Builder;

/**
 * One identity-provider session belonging to a member, as shown back to that same member.
 *
 * <p>
 * {@code current} is {@code false} on every row {@code IdentitySessions} builds: the adapter behind that port calls
 * Keycloak as the service account, never with the caller's own token, so it has no way to tell which row is the request
 * that is asking. The signed-in sessions page is the one place that compares a row against the token's {@code sid}
 * claim.
 *
 * <p>
 * {@code deviceLabel} is {@code null} for a session axonia never got to observe - one that predates the recording, or
 * whose requests carried no user agent it could read. It is deliberately not defaulted to a placeholder here: the
 * absence is a fact the page states in its own words, and a value object that invented one would take that choice away
 * from the only layer entitled to make it. The identity provider itself holds nothing of the kind: the label comes from
 * what axonia recorded of the session's own requests.
 *
 * <p>
 * {@code @Builder} rather than a six-argument constructor: PMD's {@code ExcessiveParameterList} is configured at five,
 * and a suppression is not the way this codebase answers that.
 */
@Builder(toBuilder = true)
public record SignedInSession(String id, String ipAddress, Instant startedAt, Instant lastSeenAt, boolean current,
        String deviceLabel) {

    /** A copy of this row stamped as the session the member is asking through right now. */
    public SignedInSession markCurrent() {
        return toBuilder().current(true).build();
    }

    /** A copy of this row named by the device it was reached from. */
    public SignedInSession named(DeviceLabel label) {
        return toBuilder().deviceLabel(label.value()).build();
    }
}

package dev.axonia.broker.application;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.domain.ConnectionTestFailure;
import lombok.Builder;

/**
 * What one sign-in test's verdict writes onto a connection - a parameter object for the targeted repository update, in
 * the same shape as identity's {@code AvatarOverrideUpdate}.
 *
 * <p>
 * Both verdict columns are typed as enums rather than as strings, so no caller can put an identity provider's own words
 * into {@code last_test_detail}: the constraint {@link ConnectionTestFailure} exists for is enforced by the only type
 * that reaches the column, not by a reviewer noticing. {@code detail} is null on a pass, which is the whole of what a
 * pass has to say.
 */
@Builder
public record ConnectionTestUpdate(String organizationId, Long connectionId, ConnectionTestOutcome outcome,
        ConnectionTestFailure detail) {
}

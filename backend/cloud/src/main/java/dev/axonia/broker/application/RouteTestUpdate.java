package dev.axonia.broker.application;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.domain.ConnectionTestFailure;
import lombok.Builder;

/**
 * What one sign-in test's verdict writes onto a route row - the per-alias sibling of {@link ConnectionTestUpdate}.
 * Addressed by Organization and alias rather than by connection id, because that is how the ticket names the route it
 * authorised a verdict about, and because a bare alias is realm-global with no unique index (V86), so the Organization
 * is part of the address. Same enum typing as {@link ConnectionTestUpdate}, for the same reason: only a bounded reason
 * code ever reaches {@code last_test_detail}. {@code detail} is null on a pass.
 */
@Builder
public record RouteTestUpdate(String organizationId, String keycloakIdpAlias, ConnectionTestOutcome outcome,
        ConnectionTestFailure detail) {
}

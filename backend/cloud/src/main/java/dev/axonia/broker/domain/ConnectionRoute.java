package dev.axonia.broker.domain;

import java.time.Instant;

import dev.axonia.broker.api.ConnectionTestOutcome;

/**
 * One domain a connection is routing sign-in for right now, the identity-provider alias serving it, and what the last
 * brokered sign-in test through that alias found.
 *
 * <p>
 * Every routable domain has an identity provider of its own (roadmap 0035), and every provider consumes assertions at
 * its own endpoint, so a passed test through the connection's base alias proves nothing about a second domain's reply
 * URL: the identity provider may still refuse it. The three {@code lastTest*} fields therefore answer per route, with
 * the same meaning and the same null-until-tested rule as {@link SsoConnection}'s own.
 *
 * <p>
 * A route whose {@code keycloakIdpAlias} equals the connection's base alias reads those three from the connection's own
 * columns rather than from its row, so a test that passed before the first domain existed still proves that domain's
 * route. A derived alias reads its own row. {@code lastTestDetail} is a {@link ConnectionTestFailure} name, never an
 * identity provider's words.
 */
public record ConnectionRoute(String domain, String keycloakIdpAlias, ConnectionTestOutcome lastTestOutcome,
        String lastTestDetail, Instant lastTestAt) {
}

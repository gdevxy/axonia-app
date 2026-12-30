package dev.axonia.broker.application.port.out;

import java.util.List;

/**
 * Outbound port for the brokered links between one member and the identity providers they arrive through.
 *
 * <p>
 * Separate from the broker's port for provisioning identity <em>providers</em>. A federated identity is a different
 * resource with a different lifetime: it belongs to a person, it is created by them signing in rather than by any
 * administrator's write, and destroying one signs that person out of a route into their account without touching the
 * connection at all. Nothing that reads or breaks one has any business holding a port that can also delete a customer's
 * whole connection.
 *
 * <p>
 * Both operations exist for connection succession: the record observes {@link #federatedIdentitiesOf}, and the reversal
 * calls {@link #unlink}.
 */
public interface MemberIdentityLinks {

    /**
     * The identity-provider aliases {@code subject} is federated on, in whatever order the broker answers.
     *
     * <p>
     * The one fact a connection succession cannot learn any other way. The matching happens inside Keycloak and tells
     * this application nothing, but it leaves a state behind - a link on an alias of the arriving connection beside one
     * on an alias of the connection it succeeds - and this is how the succession's record observes it.
     *
     * @param subject
     *            the member's Keycloak subject, which is the {@code id} the admin API addresses an account by
     */
    List<String> federatedIdentitiesOf(String subject);

    /**
     * Break the brokered link between {@code subject} and one identity provider, leaving the account itself untouched.
     *
     * <p>
     * An alias the member is not linked on is a no-op, so undoing twice costs a round trip and changes nothing.
     */
    void unlink(String subject, String alias);
}

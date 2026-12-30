package dev.axonia.broker.domain;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * One authorisation to record one sign-in test's verdict about one connection. {@code redeemedAt} is what spends it,
 * and the {@code @Version} column is what makes two callers racing the same ticket resolve to one winner rather than
 * two.
 */
@Getter
@Builder(toBuilder = true)
@ToString(exclude = "tokenHash")
public class ConnectionTestTicketRecord {

    private Long id;

    private String organizationId;
    private Long ssoConnectionId;

    /**
     * The alias this ticket authorises a verdict about: the connection's base alias, or one of its route rows'. It is
     * where the verdict lands and the alias the returning token has to name (see {@code ConnectionTestVerdict}).
     */
    private String keycloakIdpAlias;

    private String tokenHash;
    private Instant expiresAt;
    private Instant redeemedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}

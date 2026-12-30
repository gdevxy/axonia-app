package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.broker.domain.ConnectionTestTicketRecord;
import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * The {@code sso_connection_test_ticket} row of {@link ConnectionTestTicketRecord}, which says what each column means.
 */
@Getter
@Builder(toBuilder = true)
@ToString(exclude = "tokenHash")
@Table("sso_connection_test_ticket")
public class ConnectionTestTicketEntity implements Entity {

    @Id
    private Long id;

    private String organizationId;
    private Long ssoConnectionId;
    private String keycloakIdpAlias;

    private String tokenHash;
    private Instant expiresAt;
    private Instant redeemedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}

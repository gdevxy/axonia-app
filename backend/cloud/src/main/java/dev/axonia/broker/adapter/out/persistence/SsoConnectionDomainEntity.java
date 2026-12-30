package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/** The {@code sso_connection_domain} row of {@link SsoConnectionDomainRecord}, which says what each column means. */
@Getter
@Builder(toBuilder = true)
@ToString
@Table("sso_connection_domain")
public class SsoConnectionDomainEntity implements Entity {

    @Id
    private Long id;

    private Long ssoConnectionId;
    private String organizationId;
    private String domain;
    private String keycloakIdpAlias;
    private String lastTestOutcome; // ConnectionTestOutcome name
    private String lastTestDetail; // ConnectionTestFailure name
    private Instant lastTestAt;
    private String succeededDomain;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}

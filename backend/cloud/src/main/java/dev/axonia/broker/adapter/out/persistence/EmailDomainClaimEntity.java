package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.broker.domain.EmailDomainClaimRecord;
import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/** The {@code sso_email_domain_claim} row of {@link EmailDomainClaimRecord}, which says what each column means. */
@Getter
@Builder(toBuilder = true)
@ToString(exclude = "token")
@Table("sso_email_domain_claim")
public class EmailDomainClaimEntity implements Entity {

    @Id
    private Long id;

    private String organizationId;
    private String domain;
    private String token;
    private Instant verifiedAt;
    private String proofMethod;
    private Long vouchedByConnectionId;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}

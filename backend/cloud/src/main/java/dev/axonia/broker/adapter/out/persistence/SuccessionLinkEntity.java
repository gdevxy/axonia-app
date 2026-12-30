package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/** The {@code sso_succession_link} row of {@link SuccessionLinkRecord}, which says what each column means. */
@Getter
@Builder(toBuilder = true)
@ToString
@Table("sso_succession_link")
public class SuccessionLinkEntity implements Entity {

    @Id
    private Long id;

    private String organizationId;
    private Long ssoConnectionId;
    private String userId;
    private String matchedAddress;
    private String matchedBy; // SuccessionMatchedBy name
    private Instant linkedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}

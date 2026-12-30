package dev.axonia.broker.domain;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/** One member a succession matched, and what it matched them on. */
@Getter
@Builder(toBuilder = true)
@ToString
public class SuccessionLinkRecord {

    private Long id;

    private String organizationId;
    private Long ssoConnectionId;
    private String userId;
    private String matchedAddress;
    private String matchedBy; // SuccessionMatchedBy name
    private Instant linkedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}

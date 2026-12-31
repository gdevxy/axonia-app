package dev.axonia.broker.domain;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * One Organization's claim on one email domain. {@code token} is the random half of the TXT value an administrator has
 * to publish, and {@code verifiedAt} is the only thing that makes the domain routable.
 */
@Getter
@Builder(toBuilder = true)
@ToString(exclude = "token")
public class EmailDomainClaimRecord {

    private Long id;

    private String organizationId;
    private String domain;
    private String token;
    private Instant verifiedAt;
    private String proofMethod;
    private Long vouchedByConnectionId;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;

    public ProvedDomain provedDomain() {
        return new ProvedDomain(domain, vouchedByConnectionId);
    }
}

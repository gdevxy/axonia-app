package dev.axonia.broker.application.port.out;

import java.util.List;
import java.util.Optional;

import dev.axonia.broker.domain.EmailDomainClaimRecord;

/** Where an Organization's claims on email domains, proved or not, are kept. */
public interface EmailDomainClaimStore {

    List<EmailDomainClaimRecord> findByOrganizationIdOrderByDomain(String organizationId);

    Optional<EmailDomainClaimRecord> findByOrganizationIdAndDomain(String organizationId, String domain);

    /** The claims this Organization has actually proved, in order of their domain. */
    List<EmailDomainClaimRecord> findProved(String organizationId);

    /** Every claim one connection vouched for. */
    List<EmailDomainClaimRecord> findByOrganizationIdAndVouchedByConnectionId(String organizationId,
            Long ssoConnectionId);

    long countByOrganizationId(String organizationId);

    void deleteByOrganizationIdAndDomain(String organizationId, String domain);

    EmailDomainClaimRecord save(EmailDomainClaimRecord claim);

    void saveAll(List<EmailDomainClaimRecord> claims);
}

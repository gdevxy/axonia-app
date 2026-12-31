package dev.axonia.broker.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.EmailDomainClaimStore;
import dev.axonia.broker.domain.EmailDomainClaimRecord;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcEmailDomainClaimStore implements EmailDomainClaimStore {

    private final EmailDomainClaimRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<EmailDomainClaimRecord> findByOrganizationIdOrderByDomain(String organizationId) {

        return repository.findByOrganizationIdOrderByDomain(organizationId).stream()
                .map(JdbcEmailDomainClaimStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EmailDomainClaimRecord> findByOrganizationIdAndDomain(String organizationId, String domain) {

        return repository.findByOrganizationIdAndDomain(organizationId, domain)
                .map(JdbcEmailDomainClaimStore::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmailDomainClaimRecord> findProved(String organizationId) {

        return repository.findByOrganizationIdAndVerifiedAtNotNullOrderByDomain(organizationId).stream()
                .map(JdbcEmailDomainClaimStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmailDomainClaimRecord> findByOrganizationIdAndVouchedByConnectionId(String organizationId,
            Long ssoConnectionId) {

        return repository.findByOrganizationIdAndVouchedByConnectionId(organizationId, ssoConnectionId).stream()
                .map(JdbcEmailDomainClaimStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countByOrganizationId(String organizationId) {

        return repository.countByOrganizationId(organizationId);
    }

    @Override
    public void deleteByOrganizationIdAndDomain(String organizationId, String domain) {

        repository.deleteByOrganizationIdAndDomain(organizationId, domain);
    }

    @Override
    @Transactional
    public EmailDomainClaimRecord save(EmailDomainClaimRecord claim) {

        return toRecord(repository.save(toEntity(claim)));
    }

    @Override
    public void saveAll(List<EmailDomainClaimRecord> claims) {

        repository.saveAll(claims.stream().map(JdbcEmailDomainClaimStore::toEntity).toList());
    }

    static EmailDomainClaimRecord toRecord(EmailDomainClaimEntity entity) {

        return EmailDomainClaimRecord.builder().id(entity.getId()).organizationId(entity.getOrganizationId())
                .domain(entity.getDomain()).token(entity.getToken()).verifiedAt(entity.getVerifiedAt())
                .proofMethod(entity.getProofMethod()).vouchedByConnectionId(entity.getVouchedByConnectionId())
                .createdAt(entity.getCreatedAt()).updatedAt(entity.getUpdatedAt()).version(entity.getVersion()).build();
    }

    static EmailDomainClaimEntity toEntity(EmailDomainClaimRecord source) {

        return EmailDomainClaimEntity.builder().id(source.getId()).organizationId(source.getOrganizationId())
                .domain(source.getDomain()).token(source.getToken()).verifiedAt(source.getVerifiedAt())
                .proofMethod(source.getProofMethod()).vouchedByConnectionId(source.getVouchedByConnectionId())
                .createdAt(source.getCreatedAt()).updatedAt(source.getUpdatedAt()).version(source.getVersion()).build();
    }
}

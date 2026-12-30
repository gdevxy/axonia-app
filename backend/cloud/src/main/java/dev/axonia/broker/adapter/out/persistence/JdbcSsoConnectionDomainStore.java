package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.RouteTestUpdate;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcSsoConnectionDomainStore implements SsoConnectionDomainStore {

    private final SsoConnectionDomainRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<SsoConnectionDomainRecord> findBySsoConnectionId(Long ssoConnectionId) {

        return repository.findBySsoConnectionId(ssoConnectionId).stream().map(JdbcSsoConnectionDomainStore::toRecord)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SsoConnectionDomainRecord> findByOrganizationId(String organizationId) {

        return repository.findByOrganizationId(organizationId).stream().map(JdbcSsoConnectionDomainStore::toRecord)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SsoConnectionDomainRecord> findByOrganizationIdAndKeycloakIdpAlias(String organizationId,
            String alias) {

        return repository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, alias)
                .map(JdbcSsoConnectionDomainStore::toRecord);
    }

    @Override
    public void deleteBySsoConnectionId(Long ssoConnectionId) {

        repository.deleteBySsoConnectionId(ssoConnectionId);
    }

    @Override
    public void stampRouteTestResult(RouteTestUpdate update, Instant testedAt) {

        repository.stampRouteTestResult(update, testedAt);
    }

    @Override
    public void saveAll(List<SsoConnectionDomainRecord> domains) {

        repository.saveAll(domains.stream().map(JdbcSsoConnectionDomainStore::toEntity).toList());
    }

    @Override
    public void deleteAll(List<SsoConnectionDomainRecord> domains) {

        repository.deleteAll(domains.stream().map(JdbcSsoConnectionDomainStore::toEntity).toList());
    }

    static SsoConnectionDomainRecord toRecord(SsoConnectionDomainEntity entity) {

        return SsoConnectionDomainRecord.builder().id(entity.getId()).ssoConnectionId(entity.getSsoConnectionId())
                .organizationId(entity.getOrganizationId()).domain(entity.getDomain())
                .keycloakIdpAlias(entity.getKeycloakIdpAlias()).lastTestOutcome(entity.getLastTestOutcome())
                .lastTestDetail(entity.getLastTestDetail()).lastTestAt(entity.getLastTestAt())
                .succeededDomain(entity.getSucceededDomain()).createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt()).version(entity.getVersion()).build();
    }

    static SsoConnectionDomainEntity toEntity(SsoConnectionDomainRecord source) {

        return SsoConnectionDomainEntity.builder().id(source.getId()).ssoConnectionId(source.getSsoConnectionId())
                .organizationId(source.getOrganizationId()).domain(source.getDomain())
                .keycloakIdpAlias(source.getKeycloakIdpAlias()).lastTestOutcome(source.getLastTestOutcome())
                .lastTestDetail(source.getLastTestDetail()).lastTestAt(source.getLastTestAt())
                .succeededDomain(source.getSucceededDomain()).createdAt(source.getCreatedAt())
                .updatedAt(source.getUpdatedAt()).version(source.getVersion()).build();
    }
}

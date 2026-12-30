package dev.axonia.broker.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.SuccessionLinkSearch;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcSuccessionLinkStore implements SuccessionLinkStore {

    private final SuccessionLinkRepository repository;

    @Override
    @Transactional(readOnly = true)
    public Optional<SuccessionLinkRecord> findByOrganizationIdAndSsoConnectionIdAndUserId(String organizationId,
            Long ssoConnectionId, String userId) {

        return repository.findByOrganizationIdAndSsoConnectionIdAndUserId(organizationId, ssoConnectionId, userId)
                .map(JdbcSuccessionLinkStore::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuccessionLinkRecord> search(SuccessionLinkSearch search) {

        return repository.search(search).stream().map(JdbcSuccessionLinkStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countMatching(String organizationId, Long connectionId, String likeQuery) {

        return repository.countMatching(organizationId, connectionId, likeQuery);
    }

    @Override
    @Transactional(readOnly = true)
    public long countByOrganizationIdAndSsoConnectionId(String organizationId, Long ssoConnectionId) {

        return repository.countByOrganizationIdAndSsoConnectionId(organizationId, ssoConnectionId);
    }

    @Override
    public void purgeMatchesOf(String organizationId, Long connectionId) {

        repository.purgeMatchesOf(organizationId, connectionId);
    }

    @Override
    @Transactional
    public SuccessionLinkRecord save(SuccessionLinkRecord link) {

        return toRecord(repository.save(toEntity(link)));
    }

    @Override
    public void delete(SuccessionLinkRecord link) {

        repository.delete(toEntity(link));
    }

    static SuccessionLinkRecord toRecord(SuccessionLinkEntity entity) {

        return SuccessionLinkRecord.builder().id(entity.getId()).organizationId(entity.getOrganizationId())
                .ssoConnectionId(entity.getSsoConnectionId()).userId(entity.getUserId())
                .matchedAddress(entity.getMatchedAddress()).matchedBy(entity.getMatchedBy())
                .linkedAt(entity.getLinkedAt()).createdAt(entity.getCreatedAt()).updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion()).build();
    }

    static SuccessionLinkEntity toEntity(SuccessionLinkRecord source) {

        return SuccessionLinkEntity.builder().id(source.getId()).organizationId(source.getOrganizationId())
                .ssoConnectionId(source.getSsoConnectionId()).userId(source.getUserId())
                .matchedAddress(source.getMatchedAddress()).matchedBy(source.getMatchedBy())
                .linkedAt(source.getLinkedAt()).createdAt(source.getCreatedAt()).updatedAt(source.getUpdatedAt())
                .version(source.getVersion()).build();
    }
}

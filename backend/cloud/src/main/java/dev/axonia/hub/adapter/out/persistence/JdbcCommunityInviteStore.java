package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.domain.CommunityInvite;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcCommunityInviteStore implements CommunityInviteStore {

    private final CommunityInviteRepository repository;

    @Override
    @Transactional(readOnly = true)
    public Optional<CommunityInvite> findByCode(String code) {
        return repository.findByCode(code).map(JdbcCommunityInviteStore::toInvite);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CommunityInvite> find(String organizationId, Long id) {
        return repository.findByOrganizationIdAndId(organizationId, id).map(JdbcCommunityInviteStore::toInvite);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommunityInvite> listNewestFirst(String organizationId) {
        return repository.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
                .map(JdbcCommunityInviteStore::toInvite).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommunityInvite> listNewestFirstCreatedBy(String organizationId, String createdBy) {
        return repository.findByOrganizationIdAndCreatedByOrderByCreatedAtDesc(organizationId, createdBy).stream()
                .map(JdbcCommunityInviteStore::toInvite).toList();
    }

    @Override
    @Transactional
    public CommunityInvite add(CommunityInvite invite) {
        return toInvite(repository.save(toEntity(invite)));
    }

    @Override
    public void update(CommunityInvite invite) {
        repository.save(toEntity(invite));
    }

    @Override
    @Transactional
    public void revokeAll(String organizationId, Instant at) {
        repository.revokeAll(organizationId, at);
    }

    @Override
    @Transactional
    public void deleteAll(String organizationId) {
        repository.deleteByOrganizationId(organizationId);
    }

    @Override
    @Transactional
    public boolean consumeUse(Long inviteId) {
        return repository.consumeUse(inviteId) != 0;
    }

    static CommunityInvite toInvite(CommunityInviteEntity entity) {
        return CommunityInvite.builder().id(entity.getId()).organizationId(entity.getOrganizationId())
                .code(entity.getCode()).createdBy(entity.getCreatedBy()).expiresAt(entity.getExpiresAt())
                .maxUses(entity.getMaxUses()).useCount(entity.getUseCount()).revokedAt(entity.getRevokedAt())
                .createdAt(entity.getCreatedAt()).updatedAt(entity.getUpdatedAt()).version(entity.getVersion()).build();
    }

    static CommunityInviteEntity toEntity(CommunityInvite invite) {
        return CommunityInviteEntity.builder().id(invite.id()).organizationId(invite.organizationId())
                .code(invite.code()).createdBy(invite.createdBy()).expiresAt(invite.expiresAt())
                .maxUses(invite.maxUses()).useCount(invite.useCount()).revokedAt(invite.revokedAt())
                .createdAt(invite.createdAt()).updatedAt(invite.updatedAt()).version(invite.version()).build();
    }
}

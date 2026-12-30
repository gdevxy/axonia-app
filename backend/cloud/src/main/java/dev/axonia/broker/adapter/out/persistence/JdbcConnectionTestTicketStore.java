package dev.axonia.broker.adapter.out.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.ConnectionTestTicketStore;
import dev.axonia.broker.domain.ConnectionTestTicketRecord;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcConnectionTestTicketStore implements ConnectionTestTicketStore {

    private final ConnectionTestTicketRepository repository;

    @Override
    @Transactional(readOnly = true)
    public Optional<ConnectionTestTicketRecord> findByTokenHash(String tokenHash) {

        return repository.findByTokenHash(tokenHash).map(JdbcConnectionTestTicketStore::toRecord);
    }

    @Override
    @Transactional
    public ConnectionTestTicketRecord save(ConnectionTestTicketRecord ticket) {

        return toRecord(repository.save(toEntity(ticket)));
    }

    static ConnectionTestTicketRecord toRecord(ConnectionTestTicketEntity entity) {

        return ConnectionTestTicketRecord.builder().id(entity.getId()).organizationId(entity.getOrganizationId())
                .ssoConnectionId(entity.getSsoConnectionId()).keycloakIdpAlias(entity.getKeycloakIdpAlias())
                .tokenHash(entity.getTokenHash()).expiresAt(entity.getExpiresAt()).redeemedAt(entity.getRedeemedAt())
                .createdAt(entity.getCreatedAt()).updatedAt(entity.getUpdatedAt()).version(entity.getVersion()).build();
    }

    static ConnectionTestTicketEntity toEntity(ConnectionTestTicketRecord source) {

        return ConnectionTestTicketEntity.builder().id(source.getId()).organizationId(source.getOrganizationId())
                .ssoConnectionId(source.getSsoConnectionId()).keycloakIdpAlias(source.getKeycloakIdpAlias())
                .tokenHash(source.getTokenHash()).expiresAt(source.getExpiresAt()).redeemedAt(source.getRedeemedAt())
                .createdAt(source.getCreatedAt()).updatedAt(source.getUpdatedAt()).version(source.getVersion()).build();
    }
}

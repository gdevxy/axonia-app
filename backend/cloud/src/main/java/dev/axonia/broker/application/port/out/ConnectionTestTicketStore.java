package dev.axonia.broker.application.port.out;

import java.util.Optional;

import dev.axonia.broker.domain.ConnectionTestTicketRecord;

/** Where the tickets authorising one sign-in test verdict each are kept, found by the hash of their secret alone. */
public interface ConnectionTestTicketStore {

    Optional<ConnectionTestTicketRecord> findByTokenHash(String tokenHash);

    ConnectionTestTicketRecord save(ConnectionTestTicketRecord ticket);
}

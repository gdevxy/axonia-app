package dev.axonia.broker.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

/**
 * Resolution is by hash alone. A ticket is redeemed by a caller with no Organization in scope, so there is no
 * {@code organizationId} to narrow the lookup with - the table's {@code auth_lookup} policy exists for exactly this
 * read, and the secret behind the hash is what authorises it.
 */
public interface ConnectionTestTicketRepository extends CrudRepository<ConnectionTestTicketEntity, Long> {

    Optional<ConnectionTestTicketEntity> findByTokenHash(String tokenHash);
}

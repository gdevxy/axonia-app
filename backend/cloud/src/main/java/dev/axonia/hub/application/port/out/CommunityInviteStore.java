package dev.axonia.hub.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.axonia.hub.domain.CommunityInvite;

/** The hub's invite links. */
public interface CommunityInviteStore {

    Optional<CommunityInvite> findByCode(String code);

    Optional<CommunityInvite> find(String organizationId, Long id);

    List<CommunityInvite> listNewestFirst(String organizationId);

    List<CommunityInvite> listNewestFirstCreatedBy(String organizationId, String createdBy);

    CommunityInvite add(CommunityInvite invite);

    void update(CommunityInvite invite);

    /** Revokes every link of the hub that has not been revoked yet. */
    void revokeAll(String organizationId, Instant at);

    /** Every link of the hub is gone afterwards, as if there had never been one. */
    void deleteAll(String organizationId);

    /**
     * Atomically consumes one use, re-checking the whole validity predicate, so a racing last-use accept resolves in
     * the database. False when the invite was no longer usable.
     */
    boolean consumeUse(Long inviteId);
}

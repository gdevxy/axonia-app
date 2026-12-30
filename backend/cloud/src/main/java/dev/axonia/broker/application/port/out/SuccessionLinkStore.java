package dev.axonia.broker.application.port.out;

import java.util.List;
import java.util.Optional;

import dev.axonia.broker.application.SuccessionLinkSearch;
import dev.axonia.broker.domain.SuccessionLinkRecord;

/** Where the members a succession matched are kept, until the retention sweep purges them. */
public interface SuccessionLinkStore {

    Optional<SuccessionLinkRecord> findByOrganizationIdAndSsoConnectionIdAndUserId(String organizationId,
            Long ssoConnectionId, String userId);

    /** One page of this succession's matches, newest first, filtered by an address or a name. */
    List<SuccessionLinkRecord> search(SuccessionLinkSearch search);

    /** How many matches {@link #search} would return unpaged. */
    long countMatching(String organizationId, Long connectionId, String likeQuery);

    long countByOrganizationIdAndSsoConnectionId(String organizationId, Long ssoConnectionId);

    /** Drops this succession's whole match record. */
    void purgeMatchesOf(String organizationId, Long connectionId);

    SuccessionLinkRecord save(SuccessionLinkRecord link);

    void delete(SuccessionLinkRecord link);
}

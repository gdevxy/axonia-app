package dev.axonia.broker.application;

import dev.axonia.broker.application.port.out.SsoConnectionStore;
import lombok.Builder;

/**
 * What one {@link SsoWatchUnit#check} attempt writes onto a connection - a parameter object for the targeted repository
 * update, in the same shape as {@link ConnectionTestUpdate}, and for the identical reason: keeping
 * {@link SsoConnectionStore#stampMetadataCheck} under PMD's {@code ExcessiveParameterList} threshold of 5 once the
 * update also needs the fetched URL to guard against a stale write.
 *
 * <p>
 * {@code url} is not read back from the row inside the query - it travels with the outcome precisely so the UPDATE can
 * demand the row still names the same URL this outcome was fetched for. See
 * {@link SsoConnectionStore#stampMetadataCheck}'s own javadoc for why.
 */
@Builder
public record MetadataCheckUpdate(String organizationId, Long connectionId, String url, boolean reachable) {
}

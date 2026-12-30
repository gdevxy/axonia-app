package dev.axonia.broker.application;

import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import lombok.Builder;

/**
 * One page of {@link SuccessionLinkStore#search}: a succession's matches, narrowed by an address-or-name filter already
 * wrapped in {@code %} by the caller.
 *
 * <p>
 * A record rather than five method parameters, which PMD would refuse.
 */
@Builder
public record SuccessionLinkSearch(String organizationId, Long connectionId, String likeQuery, int limit, long offset) {
}

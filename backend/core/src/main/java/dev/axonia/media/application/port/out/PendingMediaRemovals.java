package dev.axonia.media.application.port.out;

import java.util.List;

/** Every stored image that still has to go, across all Organizations, the oldest request first. */
public interface PendingMediaRemovals {

    List<PendingMediaRemoval> all();

    record PendingMediaRemoval(String organizationId, String key) {
    }
}

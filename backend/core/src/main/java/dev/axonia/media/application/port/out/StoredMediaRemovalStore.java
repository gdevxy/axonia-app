package dev.axonia.media.application.port.out;

import java.time.Instant;
import java.util.Collection;

/** The stored images that still have to go, one Organization's at a time. */
public interface StoredMediaRemovalStore {

    void add(String organizationId, Collection<String> keys, Instant requestedAt);

    void remove(String key);
}

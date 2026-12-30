package dev.axonia.ring.application.port.out;

import java.util.Collection;
import java.util.Map;

import dev.axonia.ring.domain.Ring;

/** One ring per person at most. */
public interface RingStore {

    /** The ring each of these people wears; anybody wearing none is absent. */
    Map<String, Ring> wornBy(Collection<String> subjects);

    void put(String subject, Ring ring);

    void remove(String subject);
}

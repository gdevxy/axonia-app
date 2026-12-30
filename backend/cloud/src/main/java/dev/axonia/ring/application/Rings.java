package dev.axonia.ring.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.ring.application.port.out.RingStore;
import dev.axonia.ring.domain.Ring;
import lombok.RequiredArgsConstructor;

/** Choosing, taking off and seeing rings. */
@Service
@RequiredArgsConstructor
public class Rings {

    private final RingStore store;

    @Transactional(readOnly = true)
    public Map<String, Ring> among(Collection<String> subjects) {

        return subjects.isEmpty() ? Map.of() : store.wornBy(subjects);
    }

    @Transactional(readOnly = true)
    public Optional<Ring> wornBy(String subject) {

        return Optional.ofNullable(store.wornBy(List.of(subject)).get(subject));
    }

    @Transactional
    public void choose(String subject, Ring ring) {

        store.put(subject, ring);
    }

    @Transactional
    public void takeOff(String subject) {

        store.remove(subject);
    }
}

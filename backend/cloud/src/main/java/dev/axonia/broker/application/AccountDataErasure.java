package dev.axonia.broker.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.PersonDataEraser;
import dev.axonia.shared.api.personaldata.PersonErasure;
import lombok.RequiredArgsConstructor;

/** Everything held about one person outside any Organization, in one transaction and under their own scope. */
@Component
@RequiredArgsConstructor
public class AccountDataErasure {

    private final List<PersonDataEraser> erasers;
    private final Clock clock;

    @Transactional
    public void erase(String subject) {

        var erasure = PersonErasure.builder().subject(subject).surrogateId("erased:" + UUID.randomUUID())
                .erasedAt(clock.instant()).build();
        erasers.forEach(eraser -> eraser.erase(erasure));
    }
}

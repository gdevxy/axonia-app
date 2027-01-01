package dev.axonia.departure.application;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How many steps at the identity provider run at once, because each holds database connections until the answer comes.
 * A step never asks for a second place.
 */
@Component
public class IdentityPlaces {

    private final Semaphore places;
    private final Duration wait;
    private final ConcurrentMap<String, Turn> turns = new ConcurrentHashMap<>();

    IdentityPlaces(@Value("${axonia.identity.membership-steps.at-once:4}") int atOnce,
            @Value("${axonia.identity.membership-steps.wait:10s}") Duration wait) {

        this.places = new Semaphore(atOnce, true);
        this.wait = wait;
    }

    /** For a caller that holds a connection already. False, with nothing done, unless a place is free right now. */
    public boolean ifFree(Runnable step) {

        return within(places, System.nanoTime(), () -> {
            step.run();
            return Optional.of(true);
        }).isPresent();
    }

    /**
     * For a caller that holds no connection. One person has one step at a time, and waits for their own turn before
     * they wait for a place. Empty, with nothing done, when neither comes in time.
     */
    <T> Optional<T> inTurn(String subject, Supplier<T> step) {

        var deadline = System.nanoTime() + wait.toNanos();
        var turn = turns.compute(subject, (_, known) -> known == null ? Turn.first() : known.joined());
        try {
            return within(turn.free(), deadline, () -> within(places, deadline, () -> Optional.of(step.get())));
        } finally {
            turns.computeIfPresent(subject, (_, known) -> known.askers() == 1 ? null : known.left());
        }
    }

    private static <T> Optional<T> within(Semaphore semaphore, long deadline, Supplier<Optional<T>> step) {

        if (!acquired(semaphore, deadline - System.nanoTime())) {
            return Optional.empty();
        }
        try {
            return step.get();
        } finally {
            semaphore.release();
        }
    }

    private static boolean acquired(Semaphore semaphore, long nanos) {

        try {
            return semaphore.tryAcquire(nanos, TimeUnit.NANOSECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Kept only while somebody asks for it. */
    private record Turn(Semaphore free, int askers) {

        static Turn first() {
            return new Turn(new Semaphore(1, true), 1);
        }

        Turn joined() {
            return new Turn(free, askers + 1);
        }

        Turn left() {
            return new Turn(free, askers - 1);
        }
    }
}

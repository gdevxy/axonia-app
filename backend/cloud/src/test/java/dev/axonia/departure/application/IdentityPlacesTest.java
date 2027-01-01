package dev.axonia.departure.application;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityPlacesTest {

    private final IdentityPlaces sut = new IdentityPlaces(2, Duration.ofSeconds(5));

    @Test
    void aStepOfTheSamePersonWaitsForTheFirstAndTakesNoPlace() throws Exception {

        // given
        var begun = new CountDownLatch(1);
        var answer = new CountDownLatch(1);
        var first = CompletableFuture.supplyAsync(() -> sut.inTurn("alice", () -> {
            begun.countDown();
            return answered(answer);
        }));
        assertThat(begun.await(5, TimeUnit.SECONDS)).isTrue();
        var second = CompletableFuture.supplyAsync(() -> sut.inTurn("alice", () -> true));

        // when
        var bob = sut.inTurn("bob", () -> true);

        // then
        assertThat(bob).contains(true);
        assertThat(second).isNotDone();
        answer.countDown();
        assertThat(first).succeedsWithin(Duration.ofSeconds(5));
        assertThat(second.get(5, TimeUnit.SECONDS)).contains(true);
    }

    @Test
    void aStepThatMayNotWaitRunsOnlyWhereAPlaceIsFree() {

        // given
        var ran = new CountDownLatch(1);

        // when
        var whileBothAreTaken = sut.inTurn("alice",
                () -> sut.inTurn("bob", () -> sut.ifFree(ran::countDown)).orElseThrow());

        // then
        assertThat(whileBothAreTaken).contains(false);
        assertThat(ran.getCount()).isOne();
        assertThat(sut.ifFree(ran::countDown)).isTrue();
        assertThat(ran.getCount()).isZero();
    }

    @Test
    void aStepThatFailsGivesItsPlaceBack() {

        // given
        for (var times = 0; times < 3; times++) {
            assertThatThrownBy(() -> sut.ifFree(() -> {
                throw new IllegalStateException("no answer");
            })).isInstanceOf(IllegalStateException.class);
        }

        // when / then
        assertThat(sut.ifFree(() -> {
        })).isTrue();
    }

    private static boolean answered(CountDownLatch answer) {

        try {
            return answer.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            throw new IllegalStateException(ex);
        }
    }
}

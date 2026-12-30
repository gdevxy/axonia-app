package dev.axonia.broker.adapter.out.persistence;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each writer runs in its own committed transaction, as two concurrent requests would, because a transaction-scoped
 * lock can only be observed across transactions.
 */
@Import(OrganizationRoutingLockImpl.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class OrganizationRoutingLockTest extends JdbcTestSupport {

    private static final long HELD_LONG_ENOUGH_MS = 500;
    private static final long PATIENCE_S = 10;

    @Autowired
    private OrganizationRoutingLock lock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private ExecutorService writers;
    private final CountDownLatch firstHolds = new CountDownLatch(1);
    private final CountDownLatch firstMayCommit = new CountDownLatch(1);

    @BeforeEach
    void setUp() {

        writers = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void tearDown() {

        firstMayCommit.countDown();
        writers.shutdownNow();
    }

    @Test
    void aSecondWriteOnTheSameOrganizationWaitsForTheFirstToCommit() throws Exception {

        // given
        var first = holdUntilReleased("acme");
        var secondHolds = new CountDownLatch(1);

        // when
        var second = lockIn("acme", secondHolds);

        // then
        assertThat(secondHolds.await(HELD_LONG_ENOUGH_MS, TimeUnit.MILLISECONDS))
                .as("the second write planned while the first was still writing").isFalse();
        firstMayCommit.countDown();
        assertThat(secondHolds.await(PATIENCE_S, TimeUnit.SECONDS)).as("the first commit never released the second")
                .isTrue();
        first.get(PATIENCE_S, TimeUnit.SECONDS);
        second.get(PATIENCE_S, TimeUnit.SECONDS);
    }

    @Test
    void writesOnDifferentOrganizationsDoNotWaitForEachOther() throws Exception {

        // given
        var first = holdUntilReleased("acme");
        var secondHolds = new CountDownLatch(1);

        // when
        var second = lockIn("contoso", secondHolds);

        // then
        assertThat(secondHolds.await(PATIENCE_S, TimeUnit.SECONDS)).as("another Organization's write was held up")
                .isTrue();
        firstMayCommit.countDown();
        first.get(PATIENCE_S, TimeUnit.SECONDS);
        second.get(PATIENCE_S, TimeUnit.SECONDS);
    }

    private Future<?> holdUntilReleased(String organizationId) throws InterruptedException {

        var future = writers.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            lock.lock(organizationId);
            firstHolds.countDown();
            awaitQuietly(firstMayCommit);
        }));
        assertThat(firstHolds.await(PATIENCE_S, TimeUnit.SECONDS)).as("the first write never took the lock").isTrue();
        return future;
    }

    private Future<?> lockIn(String organizationId, CountDownLatch holds) {

        return writers.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            lock.lock(organizationId);
            holds.countDown();
        }));
    }

    private static void awaitQuietly(CountDownLatch latch) {

        try {
            latch.await(PATIENCE_S, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

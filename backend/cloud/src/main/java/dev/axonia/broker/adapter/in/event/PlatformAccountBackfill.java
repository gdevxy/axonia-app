package dev.axonia.broker.adapter.in.event;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.RealmAccountBackfill;
import dev.axonia.broker.application.RealmAccountImport;

/**
 * Fills {@code platform_account} (V109) with everybody Keycloak held before it shipped, once, in the background.
 *
 * <p>
 * The table is written on sign-in, so on its own it would know only the people who happen to sign in after it shipped.
 * {@link RealmAccountImport} walks the realm for the rest.
 *
 * <p>
 * <strong>Off the startup thread.</strong> Readiness is published only after every synchronous
 * {@code ApplicationReadyEvent} listener returns, and the walk grows with the realm, so it is handed to the application
 * task executor and the instance reports ready at once.
 *
 * <p>
 * <strong>Once.</strong> {@link RealmAccountBackfill} runs it through a durable ledger, so after the first success
 * every later start, on every replica, skips it; the sign-in writer keeps the table current from then on.
 *
 * <p>
 * Absent from the test context under {@code @ConditionalOnProperty}, for the reason {@code SuccessionRetentionSweep}
 * gives, and because it reaches the network: every cached context would otherwise call Keycloak and write rows as it
 * started. {@code PlatformAccountBackfillDisabledInTestsTest} pins the absence.
 */
@Component
@ConditionalOnProperty(prefix = "axonia.identity.platform-account-backfill", name = "enabled", matchIfMissing = true)
public class PlatformAccountBackfill {

    private final RealmAccountBackfill backfill;
    private final TaskExecutor executor;

    PlatformAccountBackfill(RealmAccountBackfill backfill,
            @Qualifier("applicationTaskExecutor") TaskExecutor executor) {

        this.backfill = backfill;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    void startInTheBackground() {

        executor.execute(backfill::runOnce);
    }
}

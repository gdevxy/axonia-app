package dev.axonia.broker.application.port.out;

/** Makes the platform account backfill a one-off across every replica and every start. */
public interface BackfillLedger {

    /**
     * {@code LEASE_LOST}: the work ran to its end, but another run reclaimed the expired lease meanwhile, so completion
     * is that run's to record.
     */
    enum Outcome {
        COMPLETED, ALREADY_COMPLETED, RUNNING_ELSEWHERE, LEASE_LOST
    }

    Outcome runOnce(Runnable work);
}

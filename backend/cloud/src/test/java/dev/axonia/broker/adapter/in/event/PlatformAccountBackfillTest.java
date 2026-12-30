package dev.axonia.broker.adapter.in.event;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.core.task.TaskExecutor;

import dev.axonia.broker.application.RealmAccountBackfill;
import dev.axonia.broker.application.RealmAccountBackfillTest;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * When {@link PlatformAccountBackfill} runs: off the startup thread. What one run does is
 * {@link RealmAccountBackfillTest}'s.
 */
@MockitoSettings
public class PlatformAccountBackfillTest {

    @Mock
    private RealmAccountBackfill backfill;

    @Mock
    private TaskExecutor executor;

    /** Readiness waits on every synchronous ApplicationReadyEvent listener, so the listener only hands the run off. */
    @Test
    void theReadyEventHandsTheRunToTheExecutorAndReturns() {

        // given
        var handedOff = ArgumentCaptor.forClass(Runnable.class);

        // when
        new PlatformAccountBackfill(backfill, executor).startInTheBackground();

        // then nothing ran on the calling thread, and the task handed off is the run
        verify(executor).execute(handedOff.capture());
        verify(backfill, never()).runOnce();
        handedOff.getValue().run();
        verify(backfill).runOnce();
    }
}

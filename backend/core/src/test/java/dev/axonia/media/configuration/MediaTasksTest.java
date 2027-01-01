package dev.axonia.media.configuration;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import dev.axonia.media.application.StoredMediaRemovalSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MediaTasksTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(StoredMediaRemovalSweep.class, () -> mock(StoredMediaRemovalSweep.class))
            .withUserConfiguration(MediaTasks.class);

    @Test
    void runsEveryFiveMinutesAfterTwo() {

        runner.run(context -> assertThat(schedule(context))
                .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(5), Duration.ofMinutes(2))));
    }

    @Test
    void eachDelayReadsItsOwnKey() {

        runner.withPropertyValues("axonia.media.removal.interval=48h", "axonia.media.removal.initial-delay=1m")
                .run(context -> assertThat(schedule(context))
                        .isEqualTo(new ClusteredTask.Every(Duration.ofHours(48), Duration.ofMinutes(1))));
    }

    @Test
    void theTaskIsNamedAfterItsSweepAndRunsItsTick() {

        runner.run(context -> {
            var task = context.getBean("storedMediaRemovalTask", ClusteredTask.class);

            task.run().run();

            assertThat(task.name()).isEqualTo("stored-media-removal");
            verify(context.getBean(StoredMediaRemovalSweep.class)).tick();
        });
    }

    private static ClusteredTask.Schedule schedule(AssertableApplicationContext context) {

        return context.getBean("storedMediaRemovalTask", ClusteredTask.class).schedule();
    }
}

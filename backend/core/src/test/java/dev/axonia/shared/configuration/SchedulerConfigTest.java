package dev.axonia.shared.configuration;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.shared.api.schedule.ClusteredTask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class SchedulerConfigTest {

    private static final ClusteredTask.Every HOURLY = new ClusteredTask.Every(Duration.ofHours(1), Duration.ZERO);

    @Test
    void tasksAreKeyedByName() {

        var sweep = new ClusteredTask("hourly-sweep", HOURLY, () -> {
        });

        assertThat(SchedulerConfig.byName(List.of(sweep))).containsEntry("hourly-sweep", sweep);
    }

    @Test
    void twoTasksWithOneNameRefuseTheStart() {

        var tasks = List.of(new ClusteredTask("hourly-sweep", HOURLY, () -> {
        }), new ClusteredTask("hourly-sweep", HOURLY, () -> {
        }));

        assertThatIllegalStateException().isThrownBy(() -> SchedulerConfig.byName(tasks))
                .withMessageContaining("hourly-sweep");
    }
}

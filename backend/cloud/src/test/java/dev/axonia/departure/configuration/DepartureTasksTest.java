package dev.axonia.departure.configuration;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import dev.axonia.departure.application.IdentityRemovalSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DepartureTasksTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(IdentityRemovalSweep.class, () -> mock(IdentityRemovalSweep.class))
            .withUserConfiguration(DepartureTasks.class);

    @Test
    void theSweepRunsEveryQuarterOfAnHour() {

        runner.run(context -> {
            var actual = context.getBean(ClusteredTask.class);
            assertThat(actual.name()).isEqualTo("identity-removal");
            assertThat(actual.schedule())
                    .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(15), Duration.ofMinutes(5)));
            actual.run().run();
            verify(context.getBean(IdentityRemovalSweep.class)).tick();
        });
    }

    @Test
    void theCadenceIsConfigurable() {

        runner.withPropertyValues("axonia.departure.identity-removal.interval=1h",
                "axonia.departure.identity-removal.initial-delay=1m")
                .run(context -> assertThat(context.getBean(ClusteredTask.class).schedule())
                        .isEqualTo(new ClusteredTask.Every(Duration.ofHours(1), Duration.ofMinutes(1))));
    }
}

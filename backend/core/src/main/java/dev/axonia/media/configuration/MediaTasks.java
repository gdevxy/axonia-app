package dev.axonia.media.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.axonia.media.application.StoredMediaRemovalSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;
import dev.axonia.shared.api.schedule.SweepHeartbeat.Sweep;

/** {@link StoredMediaRemovalSweep} runs once across the cluster. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StoredMediaRemovalSchedule.class)
public class MediaTasks {

    @Bean
    ClusteredTask storedMediaRemovalTask(StoredMediaRemovalSweep sweep, StoredMediaRemovalSchedule schedule) {

        return new ClusteredTask(Sweep.STORED_MEDIA_REMOVAL.tag(),
                new ClusteredTask.Every(schedule.interval(), schedule.initialDelay()), sweep::tick);
    }
}

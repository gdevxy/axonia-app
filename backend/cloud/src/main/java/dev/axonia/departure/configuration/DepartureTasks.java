package dev.axonia.departure.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.axonia.departure.application.DepartureMeters;
import dev.axonia.departure.application.IdentityRemovalSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;

/** {@link IdentityRemovalSweep} runs once across the cluster. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IdentityRemovalSchedule.class)
public class DepartureTasks {

    @Bean
    ClusteredTask identityRemovalTask(IdentityRemovalSweep sweep, IdentityRemovalSchedule schedule) {

        return new ClusteredTask(DepartureMeters.IDENTITY_REMOVAL.tag(),
                new ClusteredTask.Every(schedule.interval(), schedule.initialDelay()), sweep::tick);
    }
}

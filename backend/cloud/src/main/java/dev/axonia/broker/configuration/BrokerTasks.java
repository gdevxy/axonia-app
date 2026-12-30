package dev.axonia.broker.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.axonia.broker.application.BrokerMeters;
import dev.axonia.broker.application.SsoWatchSweep;
import dev.axonia.broker.application.SuccessionRetentionSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;

/** {@link SsoWatchSweep} and {@link SuccessionRetentionSweep} run once across the cluster (ADR-0009). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SsoWatchSchedule.class, SuccessionRetentionSchedule.class})
public class BrokerTasks {

    @Bean
    ClusteredTask ssoWatchTask(SsoWatchSweep sweep, SsoWatchSchedule schedule) {

        return new ClusteredTask(BrokerMeters.SSO_WATCH.tag(),
                new ClusteredTask.Every(schedule.interval(), schedule.initialDelay()), sweep::tick);
    }

    @Bean
    ClusteredTask successionRetentionTask(SuccessionRetentionSweep sweep, SuccessionRetentionSchedule schedule) {

        return new ClusteredTask(BrokerMeters.SUCCESSION_RETENTION.tag(),
                new ClusteredTask.Every(schedule.interval(), schedule.initialDelay()), sweep::tick);
    }
}

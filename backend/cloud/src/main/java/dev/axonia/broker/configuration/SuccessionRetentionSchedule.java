package dev.axonia.broker.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "axonia.identity.succession-retention")
record SuccessionRetentionSchedule(@DefaultValue("24h") Duration interval, @DefaultValue("15m") Duration initialDelay) {
}

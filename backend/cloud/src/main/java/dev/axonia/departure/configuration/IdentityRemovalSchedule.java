package dev.axonia.departure.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "axonia.departure.identity-removal")
record IdentityRemovalSchedule(@DefaultValue("15m") Duration interval, @DefaultValue("5m") Duration initialDelay) {
}

package dev.axonia.media.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "axonia.media.removal")
record StoredMediaRemovalSchedule(@DefaultValue("5m") Duration interval, @DefaultValue("2m") Duration initialDelay) {
}

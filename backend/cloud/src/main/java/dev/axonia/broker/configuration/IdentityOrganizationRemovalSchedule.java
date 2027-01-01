package dev.axonia.broker.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "axonia.identity.organization-removal")
record IdentityOrganizationRemovalSchedule(@DefaultValue("5m") Duration interval,
        @DefaultValue("3m") Duration initialDelay) {
}

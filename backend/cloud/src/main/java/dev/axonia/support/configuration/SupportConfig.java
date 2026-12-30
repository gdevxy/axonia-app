package dev.axonia.support.configuration;

import java.time.Duration;
import java.util.random.RandomGenerator;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.axonia.shared.api.ratelimit.RateLimiters;
import dev.axonia.support.application.ReportRateLimiter;
import dev.axonia.support.application.SupportBuildId;
import dev.axonia.support.application.SupportRandom;

/** The beans this module owns that are not simply component-scanned adapters. */
@Configuration
@EnableConfigurationProperties({SupportProperties.class, MailCredential.class, CommunicationSender.class})
public class SupportConfig {

    @Bean
    public ReportRateLimiter reportRateLimiter(RateLimiters rateLimiters) {

        return new ReportRateLimiter(rateLimiters.create("support-report", 5, Duration.ofHours(1)));
    }

    @Bean
    SupportRandom supportRandom() {

        return new SupportRandom(RandomGenerator.getDefault());
    }

    /**
     * The running build's identity, for the mail's Build line. A Supplier rather than the BuildProperties bean directly
     * so the assembler stays testable without a build-info resource, and so a local run without one degrades to a
     * readable marker rather than failing to start.
     */
    @Bean
    SupportBuildId supportBuildId(ObjectProvider<BuildProperties> buildProperties) {

        return new SupportBuildId(() -> {
            var properties = buildProperties.getIfAvailable();
            return properties == null ? "development" : properties.getVersion() + "-" + properties.getTime();
        });
    }
}

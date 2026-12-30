package dev.axonia.support.configuration;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The Cloud's sender address, under the key it has always had. */
@Validated
@ConfigurationProperties(prefix = "axonia.communication")
public record CommunicationSender(@NotBlank String from) {
}

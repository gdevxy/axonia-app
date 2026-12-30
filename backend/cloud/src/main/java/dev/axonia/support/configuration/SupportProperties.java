package dev.axonia.support.configuration;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import dev.axonia.support.application.ReportRouting;
import dev.axonia.support.domain.ReportCategory;

/**
 * Where a report goes and how it gets there.
 *
 * <p>
 * The two intake addresses are configuration rather than code because they must never appear in a published surface:
 * mail to them becomes a tracked issue with no human in the middle, which is what makes them valuable and what makes
 * exposing them dangerous.
 *
 * <p>
 * The marker carries the placeholder Pattern for the reason {@code EdgeProperties} documents at length: an absent
 * deployment variable leaves {@code ${...}} unresolved and the binder hands over the literal text rather than failing.
 * That would turn the pipe's only guard into a constant string, reproducible by anybody who ever saw one intake mail.
 * {@code Size} then keeps a real marker long enough not to be guessed. The SMTP credential is guarded the same way, one
 * prefix over, by {@link MailCredential}.
 */
@Validated
@ConfigurationProperties(prefix = "axonia.support")
public record SupportProperties(@NotBlank @Email String incidentAddress, @NotBlank @Email String enhancementAddress,
        @NotBlank @Email String fromAddress,
        @NotBlank @Size(min = 32) @Pattern(regexp = "(?!.*\\$\\{).*", message = "must be a resolved value, not an unresolved property placeholder") String intakeMarker)
        implements
            ReportRouting {

    @Override
    public String addressFor(ReportCategory category) {

        return category == ReportCategory.INCIDENT ? incidentAddress : enhancementAddress;
    }
}

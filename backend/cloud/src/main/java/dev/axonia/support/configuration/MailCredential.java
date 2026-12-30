package dev.axonia.support.configuration;

import jakarta.validation.constraints.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Binds nothing but the SMTP password, purely to refuse a boot that would look healthy and then fail every send.
 *
 * <p>
 * Spring Boot's own {@code MailProperties} owns this prefix and carries no validation, and the binder does not fail on
 * an unresolved {@code ${...}} - it hands over the literal placeholder text. In production that becomes an
 * authentication failure on the first report a member ever files, long after the deploy that caused it. A second
 * binding of the same prefix is the cheapest way to catch it at startup instead. A profile with no SMTP credential at
 * all, which is every local and test context, binds null and passes: {@code Pattern} ignores null by definition.
 */
@Validated
@ConfigurationProperties(prefix = "spring.mail")
record MailCredential(
        @Pattern(regexp = "(?!.*\\$\\{).*", message = "must be a resolved value, not an unresolved property placeholder") String password) {
}

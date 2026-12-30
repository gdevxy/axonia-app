package dev.axonia.support.application;

import java.util.function.Supplier;

/**
 * Wraps the module's build-id {@code Supplier<String>}, on the same grounds as {@link ReportRateLimiter} -
 * {@code Supplier<String>} is a type any other module could register without a thought, so a bare bean of it would be
 * ambiguous the moment one did.
 */
public record SupportBuildId(Supplier<String> supplier) {
}

package dev.axonia.support.application;

import java.util.random.RandomGenerator;

/** Wraps the module's {@link RandomGenerator}, on the same grounds as {@link ReportRateLimiter}. */
public record SupportRandom(RandomGenerator random) {
}

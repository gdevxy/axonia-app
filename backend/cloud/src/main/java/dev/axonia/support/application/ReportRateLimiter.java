package dev.axonia.support.application;

import dev.axonia.shared.api.ratelimit.RateLimiter;

/**
 * Wraps the single {@link RateLimiter} this module needs, following the same idiom as
 * {@code AgentSecurityConfig.McpRateLimiters}: a bare {@code RateLimiter} bean would be ambiguous the moment another
 * module registers one of its own, tellable apart only by Spring's fragile parameter-name fallback.
 */
public record ReportRateLimiter(RateLimiter limiter) {
}

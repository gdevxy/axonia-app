package dev.axonia.broker.api;

import java.time.Instant;

/**
 * A person known to axonia, as {@link PlatformAccounts#recordIfAbsent} records them: their subject, the latest email
 * and display name known for them, and when axonia first saw them.
 */
public record PlatformAccount(String subject, String email, String displayName, Instant firstSeenAt) {
}

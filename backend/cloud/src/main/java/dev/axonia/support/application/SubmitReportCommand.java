package dev.axonia.support.application;

import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import lombok.Builder;

/**
 * What the caller is asking to file. A record rather than six parameters, per the repository's PMD rule.
 *
 * <p>
 * {@code page} and {@code browser} are the only client-supplied facts a report carries. Everything else about the
 * caller is resolved server-side, so nothing here can displace a trusted fact.
 */
@Builder
public record SubmitReportCommand(ReportCategory category, Blocking blocking, String summary, String detail,
        String page, String browser) {
}

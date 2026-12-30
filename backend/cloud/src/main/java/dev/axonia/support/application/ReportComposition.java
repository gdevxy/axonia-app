package dev.axonia.support.application;

import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;
import lombok.Builder;

/** Everything {@link ReportMail#compose} needs, as one record rather than eight parameters. */
@Builder
record ReportComposition(ReportReference reference, ReportCategory category, Blocking blocking, String summary,
        String detail, ReportContext context, String to, String from, String marker) {
}

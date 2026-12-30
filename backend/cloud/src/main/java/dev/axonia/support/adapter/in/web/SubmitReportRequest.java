package dev.axonia.support.adapter.in.web;

import dev.axonia.support.application.SubmitReportCommand;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;

/**
 * The JSON body of {@code POST /axonia/support/reports}.
 *
 * <p>
 * It has exactly six components, and that is the trust boundary made structural: there is no field for the
 * organization, the reporter's identity or their permissions, so no request can supply one. Every such fact is resolved
 * server-side. Adding a component here would widen what a client can assert, so anything added must be something a
 * client lying about only harms their own report.
 */
public record SubmitReportRequest(ReportCategory category, Blocking blocking, String summary, String detail,
        String page, String browser) {

    SubmitReportCommand toCommand() {

        return SubmitReportCommand.builder().category(category).blocking(blocking).summary(summary).detail(detail)
                .page(page).browser(browser).build();
    }
}

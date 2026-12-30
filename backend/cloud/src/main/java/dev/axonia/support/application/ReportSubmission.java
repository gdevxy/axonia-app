package dev.axonia.support.application;

import org.springframework.stereotype.Service;

import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.support.application.port.out.ReportContextSource;
import dev.axonia.support.application.port.out.ReportDispatcher;
import dev.axonia.support.application.port.out.ReportReceipts;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;
import lombok.RequiredArgsConstructor;

/**
 * Files one report: validate, check the budget, assemble the context, mint a reference, record a pending receipt,
 * dispatch, settle.
 *
 * <p>
 * The ordering is the design. The receipt is written and committed before the outbound call so the reference always
 * names something axonia owns and a failed send is a measurable FAILED row rather than a report nobody knows was
 * attempted. The commit comes first so no database transaction is ever open across a five second HTTP request - the two
 * writes are {@code REQUIRES_NEW} in {@code JdbcReportReceipts} for exactly that reason, and this method is
 * deliberately NOT {@code @Transactional}.
 *
 * <p>
 * Caps on the two text fields serve intake quality before abuse control: a subject longer than a screen and a body
 * longer than a scroll make an issue nobody can triage. Both are trimmed before the cap is checked and before they are
 * composed into the mail, so leading or trailing whitespace a non-browser caller sent straight through cannot push a
 * borderline value over the cap in either direction, and never rides along into the issue title or body.
 *
 * <p>
 * Any {@code RuntimeException} the dispatch throws - not only
 * {@link dev.axonia.support.application.ReportUndeliverableException} - settles the receipt {@code FAILED} before it
 * propagates. {@code PENDING} is reserved for the process dying between the commit and the send; a live process that
 * threw is not that case, and every other failure mode deserves the same measurable outcome.
 */
@Service
@RequiredArgsConstructor
public class ReportSubmission {

    static final int SUMMARY_MAX = 120;
    static final int DETAIL_MAX = 4000;

    private final ReportReceipts receipts;
    private final ReportDispatcher dispatcher;
    private final ReportContextSource contexts;
    private final ReportRouting routing;
    private final ReportRateLimiter rateLimiter;
    private final SupportRandom random;

    public ReportReference submit(SubmitReportCommand command) {

        var summary = trim(command.summary());
        var detail = trim(command.detail());
        validate(command, summary, detail);
        var context = contexts.assemble(command.page(), command.browser());

        var attempt = rateLimiter.limiter().tryConsume(context.reporterSubject());
        if (!attempt.allowed()) {
            throw new ReportRateLimitedException(attempt);
        }

        var reference = ReportReference.mint(random.random());
        receipts.recordPending(reference, context, command.category(), command.blocking());

        try {
            dispatcher.dispatch(ReportMail.compose(ReportComposition.builder().reference(reference)
                    .category(command.category()).blocking(command.blocking()).summary(summary).detail(detail)
                    .context(context).to(routing.addressFor(command.category())).from(routing.fromAddress())
                    .marker(routing.intakeMarker()).build()));
        } catch (RuntimeException failure) {
            receipts.settle(reference, false);
            throw failure;
        }
        receipts.settle(reference, true);
        return reference;
    }

    private void validate(SubmitReportCommand command, String summary, String detail) {

        require(command.category() != null, "category_required", "A report needs a category.");
        require(notBlank(summary), "summary_required", "A report needs a one-line summary.");
        require(notBlank(detail), "detail_required", "A report needs some detail.");
        require(summary.length() <= SUMMARY_MAX, "summary_too_long",
                "Keep the summary under " + SUMMARY_MAX + " characters; it becomes the title.");
        require(detail.length() <= DETAIL_MAX, "detail_too_long",
                "Keep the detail under " + DETAIL_MAX + " characters.");
        require(command.category() == ReportCategory.INCIDENT || command.blocking() == null, "blocking_not_applicable",
                "Only a report of something broken carries how much it blocks you.");
        require(command.category() != ReportCategory.INCIDENT || command.blocking() != null, "blocking_required",
                "Tell us how much this is blocking you.");
    }

    private static String trim(String value) {

        return value == null ? null : value.trim();
    }

    private static boolean notBlank(String value) {

        return value != null && !value.isBlank();
    }

    private static void require(boolean condition, String code, String message) {

        if (!condition) {
            throw new ValidationException(code, message);
        }
    }
}

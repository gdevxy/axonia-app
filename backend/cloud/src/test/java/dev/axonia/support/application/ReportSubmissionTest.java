package dev.axonia.support.application;

import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

import dev.axonia.FakeRateLimitStore;
import dev.axonia.shared.api.ratelimit.RateLimiters;
import dev.axonia.support.application.port.out.FakeReportReceipts;
import dev.axonia.support.application.port.out.StubContextAssembler;
import dev.axonia.support.configuration.SupportConfig;
import dev.axonia.support.configuration.SupportProperties;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The service's own decisions, with both ports faked: validation, the rate-limit ceiling, and the ordering that makes a
 * failed send a settled FAILED receipt rather than a lost report.
 *
 * <p>
 * Written against fakes rather than Mockito stubs because every assertion here is about state after the fact - what the
 * receipt says, what the transport received - and a fake answers that without a verify() per interaction.
 */
class ReportSubmissionTest {

    private final FakeReportReceipts receipts = new FakeReportReceipts();
    private final FakeReportDispatcher dispatcher = new FakeReportDispatcher();

    private static SupportProperties properties() {

        return new SupportProperties("incidents@example.test", "features@example.test", "reports@example.test",
                "0123456789abcdef0123456789abcdef");
    }

    private ReportSubmission submission() {

        return new ReportSubmission(receipts, dispatcher, StubContextAssembler.ordinary(), properties(),
                new SupportConfig()
                        .reportRateLimiter(new RateLimiters(new FakeRateLimitStore(), new SimpleMeterRegistry())),
                new SupportRandom(RandomGenerator.getDefault()));
    }

    private static SubmitReportCommand incident(String summary, String detail) {

        return SubmitReportCommand.builder().category(ReportCategory.INCIDENT).blocking(Blocking.CRITICAL)
                .summary(summary).detail(detail).page("/events/482").browser("Chrome 141 on macOS").build();
    }

    @Test
    void acceptedSubmitSettlesTheReceiptAndReturnsTheReference() {

        var reference = submission().submit(incident("It broke", "The page went blank."));

        assertThat(reference.value()).startsWith("AX-");
        assertThat(receipts.deliveryOf(reference)).isEqualTo("ACCEPTED");
        assertThat(dispatcher.lastSubject()).contains(reference.value()).contains("[critical]").contains("It broke");
    }

    /**
     * The receipt must exist before the send, and must be settled FAILED after it, so a refusal is a measurable failure
     * rather than a reference that was never issued and a report nobody knows was attempted.
     */
    @Test
    void refusedSendSettlesTheReceiptFailedAndPropagatesRetryably() {

        dispatcher.refuseNext();
        var service = submission();

        assertThatThrownBy(() -> service.submit(incident("It broke", "Blank page.")))
                .isInstanceOf(ReportUndeliverableException.class);
        assertThat(receipts.onlyDelivery()).isEqualTo("FAILED");
    }

    /**
     * The receipt-settling logic must not special-case
     * {@link dev.axonia.support.application.ReportUndeliverableException}: any other {@code RuntimeException} the
     * dispatcher raises is just as much a live process that threw, not the process dying between the commit and the
     * send, and deserves the same measurable FAILED outcome rather than an orphaned PENDING row.
     */
    @Test
    void anUnexpectedDispatchFailureStillSettlesTheReceiptFailedAndPropagates() {

        dispatcher.explodeNext();
        var service = submission();

        assertThatThrownBy(() -> service.submit(incident("It broke", "Blank page.")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(receipts.onlyDelivery()).isEqualTo("FAILED");
    }

    /**
     * The browser trims via its Zod schema, but a non-browser caller can put whitespace straight into a command. The
     * trimmed text, not the padded one, must be what reaches the mail.
     */
    @Test
    void trimsLeadingAndTrailingWhitespaceBeforeComposingTheMail() {

        var service = submission();

        var reference = service.submit(incident("  It broke  ", "  Blank page.  "));

        assertThat(dispatcher.lastSubject()).isEqualTo("[" + reference.value() + "][critical] It broke");
        assertThat(dispatcher.lastBody()).startsWith("Blank page.");
    }

    @Test
    void anEnhancementCarriesNoBlockingLevel() {

        var command = SubmitReportCommand.builder().category(ReportCategory.ENHANCEMENT).summary("Add dark mode")
                .detail("It would help at night.").page("/x").browser("Chrome").build();

        var reference = submission().submit(command);

        assertThat(dispatcher.lastSubject()).isEqualTo("[" + reference.value() + "] Add dark mode");
    }

    @Test
    void rejectsABlockingLevelOnAnEnhancement() {

        var command = SubmitReportCommand.builder().category(ReportCategory.ENHANCEMENT).blocking(Blocking.CRITICAL)
                .summary("Add dark mode").detail("Please.").page("/x").browser("Chrome").build();
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsASummaryOverTheCap() {

        var service = submission();
        var command = incident("x".repeat(121), "Detail.");

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
        assertThat(receipts.count()).isZero();
    }

    @Test
    void rejectsADetailOverTheCap() {

        var service = submission();
        var command = incident("Fine", "y".repeat(4001));

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsACommandWithNoCategory() {

        var command = SubmitReportCommand.builder().summary("Fine").detail("Detail.").page("/x").browser("Chrome")
                .build();
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsAMissingSummary() {

        var command = incident(null, "Detail.");
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsABlankSummary() {

        var command = incident("   ", "Detail.");
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsAMissingDetail() {

        var command = incident("Fine", null);
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsABlankDetail() {

        var command = incident("Fine", "   ");
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    @Test
    void rejectsAnIncidentWithNoBlockingLevel() {

        var command = SubmitReportCommand.builder().category(ReportCategory.INCIDENT).summary("Fine").detail("Detail.")
                .page("/x").browser("Chrome").build();
        var service = submission();

        assertThatThrownBy(() -> service.submit(command))
                .isInstanceOf(dev.axonia.shared.api.error.ValidationException.class);
    }

    /** A loop on this endpoint becomes GitHub issues, so the ceiling matters more here than elsewhere. */
    @Test
    void refusesTheSixthReportInAnHour() {

        var service = submission();
        for (var i = 0; i < 5; i++) {
            service.submit(incident("Report " + i, "Detail."));
        }

        var refusal = org.assertj.core.api.Assertions.catchThrowableOfType(
                () -> service.submit(incident("One too many", "Detail.")), ReportRateLimitedException.class);
        assertThat(refusal.retryAfterSeconds()).isEqualTo(720L);
        assertThat(receipts.count()).isEqualTo(5);
    }

    /** Distinct addresses per category is the routing, so a mis-routed category is a silently lost report. */
    @Test
    void routesEachCategoryToItsOwnAddress() {

        var service = submission();

        service.submit(incident("Broken", "Detail."));
        assertThat(dispatcher.lastTo()).isEqualTo("incidents@example.test");

        service.submit(SubmitReportCommand.builder().category(ReportCategory.ENHANCEMENT).summary("Idea")
                .detail("Detail.").page("/x").browser("Chrome").build());
        assertThat(dispatcher.lastTo()).isEqualTo("features@example.test");
    }
}

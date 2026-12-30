package dev.axonia.support.adapter.out.mail;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import dev.axonia.shared.api.metrics.IntegrationMetrics;
import dev.axonia.support.application.ReportMail;
import dev.axonia.support.application.ReportUndeliverableException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The adapter's own decisions: the mapping from {@link ReportMail} onto a message, and turning a transport refusal into
 * a retryable {@link ReportUndeliverableException}.
 *
 * <p>
 * A fake sender rather than a real SMTP server, because the message this builds is a plain Spring DTO that Spring
 * itself converts and sends. Standing up an SMTP server would be asserting Spring's conversion, not ours.
 */
class SmtpReportDispatcherTest {

    /** Obviously fake, 32 hex characters - shaped like the real intake marker without being it. */
    private static final String FAKE_MARKER = "deadbeefdeadbeefdeadbeefdeadbeef";

    private static final ReportMail MAIL = ReportMail.builder().to("incidents@example.test")
            .from("noreply@example.test").replyTo("member@example.test").subject("[AX-7FK3Q2][critical] It broke")
            .body("The page went blank.\naxonia-intake: " + FAKE_MARKER).build();

    private final CapturingMailSender sender = new CapturingMailSender();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final IntegrationMetrics metrics = new IntegrationMetrics(registry);
    private final SmtpReportDispatcher dispatcher = new SmtpReportDispatcher(sender, metrics);

    @Test
    void mapsEveryFieldOfTheReportOntoTheMessage() {

        dispatcher.dispatch(MAIL);

        assertThat(sender.sent.getFrom()).isEqualTo("noreply@example.test");
        assertThat(sender.sent.getTo()).containsExactly("incidents@example.test");
        assertThat(sender.sent.getReplyTo()).isEqualTo("member@example.test");
        assertThat(sender.sent.getSubject()).isEqualTo("[AX-7FK3Q2][critical] It broke");
        assertThat(sender.sent.getText()).contains("The page went blank.");
    }

    /**
     * A reporter with no {@code email} claim mints a mail whose {@code replyTo} is null. The message must simply carry
     * no reply-to, so a triager's reply falls back to the from address rather than the send failing.
     */
    @Test
    void aMailWithNoReplyToCarriesNoReplyToOnTheMessage() {

        var mailWithNoReplyTo = ReportMail.builder().to("incidents@example.test").from("noreply@example.test")
                .replyTo(null).subject("[AX-7FK3Q2] It broke").body("No address on file.").build();

        dispatcher.dispatch(mailWithNoReplyTo);

        assertThat(sender.sent.getReplyTo()).isNull();
        assertThat(sender.sent.getTo()).containsExactly("incidents@example.test");
    }

    @Test
    void aRefusedSendBecomesAnUndeliverableReport() {

        sender.refuseNext();

        assertThatThrownBy(() -> dispatcher.dispatch(MAIL)).isInstanceOf(ReportUndeliverableException.class);
    }

    /** The marker is a secret. A failure message that quoted the body would put it in a log. */
    @Test
    void theFailureMessageNeverQuotesTheMailBody() {

        sender.refuseNext();

        assertThatThrownBy(() -> dispatcher.dispatch(MAIL)).hasMessageNotContaining("The page went blank.")
                .hasMessageNotContaining(FAKE_MARKER);
    }

    @Test
    void countsADispatchedReportAsACallToTheProvider() {

        dispatcher.dispatch(MAIL);

        assertThat(calls("success")).isEqualTo(1.0);
    }

    /**
     * The whole reason the counter exists: a transport that starts refusing must show up on a graph rather than in the
     * absence of a report nobody knew was owed.
     */
    @Test
    void countsARefusedSendAsAFailedCall() {

        sender.refuseNext();

        assertThatThrownBy(() -> dispatcher.dispatch(MAIL)).isInstanceOf(ReportUndeliverableException.class);

        assertThat(calls("failure")).isEqualTo(1.0);
    }

    private double calls(String outcome) {

        return registry.get("axonia.integration.calls").tag("integration", "smtp").tag("outcome", outcome).counter()
                .count();
    }

    /**
     * Extends the real sender and overrides only the one method the adapter calls, so the fake cannot drift from the
     * interface as {@code JavaMailSender} grows.
     */
    private static final class CapturingMailSender extends JavaMailSenderImpl {

        private SimpleMailMessage sent;
        private boolean refuse;

        void refuseNext() {

            refuse = true;
        }

        @Override
        public void send(SimpleMailMessage... messages) {

            if (refuse) {
                throw new MailSendException("the transport said no");
            }
            sent = messages[0];
        }
    }
}

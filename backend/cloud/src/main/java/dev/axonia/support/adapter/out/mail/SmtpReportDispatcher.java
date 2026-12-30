package dev.axonia.support.adapter.out.mail;

import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.metrics.IntegrationMetrics;
import dev.axonia.shared.api.metrics.IntegrationMetrics.Integration;
import dev.axonia.support.application.ReportMail;
import dev.axonia.support.application.ReportUndeliverableException;
import dev.axonia.support.application.port.out.ReportDispatcher;

/**
 * Sends the composed report over SMTP, the same transport the identity provider already uses for its own mail. Only the
 * endpoint moves between environments: Mailpit locally, the SMTP relay (Resend in the Cloud) on 2587 in production,
 * which is the port that survives Railway dropping outbound 25, 465 and 587. See {@code docs/adr/0022}.
 *
 * <p>
 * One dispatched report is one call against the {@code smtp} integration: {@code JavaMailSender#send} connects,
 * authenticates, sends and disconnects in the one invocation, so there is no separate connection to count here the way
 * {@code SmtpDelivery} counts one for its batch.
 *
 * <p>
 * No failure message or log line ever quotes the mail body. The body carries the intake marker, which is the only guard
 * on the downstream pipe, and a log is exactly where a secret should not be.
 */
@Component
class SmtpReportDispatcher implements ReportDispatcher {

    private final JavaMailSender mailSender;

    private final IntegrationMetrics metrics;

    SmtpReportDispatcher(JavaMailSender mailSender, IntegrationMetrics metrics) {

        this.mailSender = mailSender;
        this.metrics = metrics;
    }

    @Override
    public void dispatch(ReportMail mail) {

        var message = new SimpleMailMessage();
        message.setFrom(mail.from());
        message.setTo(mail.to());
        if (mail.replyTo() != null) {
            message.setReplyTo(mail.replyTo());
        }
        message.setSubject(mail.subject());
        message.setText(mail.body());
        try {
            metrics.run(Integration.SMTP, () -> mailSender.send(message));
        } catch (MailException failure) {
            throw new ReportUndeliverableException(
                    "The report could not be handed to the mail transport for " + mail.to(), failure);
        }
    }
}

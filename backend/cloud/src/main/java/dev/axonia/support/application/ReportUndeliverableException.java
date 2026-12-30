package dev.axonia.support.application;

/**
 * The transport did not accept the report. Retryable by definition: nothing downstream has seen it, and the reporter
 * still has their text in front of them.
 */
public class ReportUndeliverableException extends RuntimeException {

    public ReportUndeliverableException(String message, Throwable cause) {

        super(message, cause);
    }
}

package dev.axonia.support.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.support.application.ReportRateLimitedException;
import dev.axonia.support.application.ReportUndeliverableException;

/**
 * Module-scoped advice, keeping support-specific types out of the root {@code GlobalExceptionHandler} exactly as
 * {@code PrivacyExceptionHandler} and {@code SsoExceptionHandler} do.
 *
 * <p>
 * 502 rather than 500 for an undeliverable report: nothing on axonia's side failed, a downstream transport declined,
 * and the operation is safe to retry with the same text. The message is deliberately generic - the cause carries the
 * intake address and the mail carried the marker, and neither belongs in a response body.
 */
@RestControllerAdvice(assignableTypes = SupportController.class)
class SupportExceptionHandler {

    private static final String UNDELIVERABLE_CODE = "REPORT_UNDELIVERABLE";
    private static final String RATE_LIMITED_CODE = "REPORT_RATE_LIMITED";

    @ExceptionHandler(ReportUndeliverableException.class)
    ProblemDetail handleUndeliverable() {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "We could not send that report. Your text is still here, so please try again.");
        problem.setProperty("code", UNDELIVERABLE_CODE);
        return problem;
    }

    @ExceptionHandler(ReportRateLimitedException.class)
    ResponseEntity<ProblemDetail> handleRateLimited(ReportRateLimitedException ex) {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        problem.setProperty("code", RATE_LIMITED_CODE);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds())).body(problem);
    }
}

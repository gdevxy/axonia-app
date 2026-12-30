package dev.axonia.broker.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.broker.domain.SignedInSessionsRateLimitedException;

/**
 * Module-scoped advice for {@link SignedInSessionController}, keeping the revoke rate limit's mapping out of the root
 * {@code GlobalExceptionHandler} exactly as {@link EmailDomainClaimExceptionHandler} does for its own controller.
 */
@RestControllerAdvice(assignableTypes = SignedInSessionController.class)
class SignedInSessionExceptionHandler {

    private static final String RATE_LIMITED_CODE = "SIGNED_IN_SESSION_REVOKE_RATE_LIMITED";

    @ExceptionHandler(SignedInSessionsRateLimitedException.class)
    ResponseEntity<ProblemDetail> handleRateLimited(SignedInSessionsRateLimitedException ex) {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        problem.setProperty("code", RATE_LIMITED_CODE);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds())).body(problem);
    }
}

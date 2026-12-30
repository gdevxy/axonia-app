package dev.axonia.broker.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.broker.domain.BadSsoMetadataException;
import dev.axonia.broker.domain.BrokerVerificationException;

/**
 * Scoped controller advice that maps {@link BadSsoMetadataException} to HTTP 400.
 *
 * <p>
 * Kept within the {@code broker} module so that the shared
 * {@link dev.axonia.shared.adapter.in.web.GlobalExceptionHandler} does not need to reference {@code broker.domain}
 * types - preserving the Spring Modulith module boundary ({@code shared} must not depend on another module's layers).
 */
@RestControllerAdvice(assignableTypes = SsoConnectionController.class)
class SsoExceptionHandler {

    @ExceptionHandler(BadSsoMetadataException.class)
    ProblemDetail handleBadSsoMetadata(BadSsoMetadataException ex) {

        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(BrokerVerificationException.class)
    ProblemDetail handleBrokerVerification(BrokerVerificationException ex) {

        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }
}

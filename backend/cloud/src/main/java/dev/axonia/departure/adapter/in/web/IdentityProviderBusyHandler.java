package dev.axonia.departure.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.departure.application.IdentityProviderBusyException;

/** For every module's controllers, because joining an Organization reaches the identity provider through this one. */
@RestControllerAdvice
class IdentityProviderBusyHandler {

    @ExceptionHandler(IdentityProviderBusyException.class)
    ProblemDetail handle(IdentityProviderBusyException ex) {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setProperty("code", "identity_provider_busy");
        return problem;
    }
}

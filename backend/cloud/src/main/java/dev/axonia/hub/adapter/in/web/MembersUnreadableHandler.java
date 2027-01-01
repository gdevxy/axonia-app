package dev.axonia.hub.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.hub.application.MembersUnreadableException;

/** 502, because the identity provider failed and not axonia, and the same request is safe to repeat. */
@RestControllerAdvice(assignableTypes = ConversionController.class)
class MembersUnreadableHandler {

    @ExceptionHandler(MembersUnreadableException.class)
    ProblemDetail handle(MembersUnreadableException ex) {

        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }
}

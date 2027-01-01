package dev.axonia.hub.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import dev.axonia.hub.application.MembersChangedException;

/** Answers with everybody who belongs as of now, so that the Owner decides again on a list that is complete. */
@RestControllerAdvice
public class MembersChangedHandler {

    @ExceptionHandler(MembersChangedException.class)
    ProblemDetail handle(MembersChangedException ex) {

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setProperty("code", "members_changed");
        problem.setProperty("members", ex.getMembers());
        return problem;
    }
}

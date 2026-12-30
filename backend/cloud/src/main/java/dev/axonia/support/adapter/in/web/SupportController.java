package dev.axonia.support.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.support.application.ReportSubmission;
import dev.axonia.support.application.SubmittedReport;
import lombok.RequiredArgsConstructor;

/**
 * Files a report from inside the product. Reachable by every signed-in member, enterprise and hub alike: the person who
 * saw the bug is the person worth hearing from, and volume is a rate-limit concern rather than an audience one.
 *
 * <p>
 * There is deliberately no path variable and no identity in the body, so this endpoint can only ever file as its own
 * caller.
 */
@RestController
@RequestMapping("/${spring.application.name}/support")
@RequiredArgsConstructor
public class SupportController {

    private final ReportSubmission submission;

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    SubmittedReport file(@RequestBody SubmitReportRequest request) {

        return new SubmittedReport(submission.submit(request.toCommand()).value());
    }
}

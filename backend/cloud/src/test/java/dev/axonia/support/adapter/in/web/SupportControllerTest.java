package dev.axonia.support.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.shared.api.ratelimit.RateLimitDecision;
import dev.axonia.support.application.ReportRateLimitedException;
import dev.axonia.support.application.ReportSubmission;
import dev.axonia.support.application.ReportUndeliverableException;
import dev.axonia.support.application.SubmitReportCommand;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

@WebMvcTest(controllers = SupportController.class)
class SupportControllerTest extends ControllerTestSupport {

    @MockitoBean
    private ReportSubmission submission;

    private static final String INCIDENT_BODY = """
            {"category":"INCIDENT","blocking":"CRITICAL","summary":"Publish blanks the page",
             "detail":"I clicked Publish and the page went blank.","page":"/events/482",
             "browser":"Chrome 141 on macOS"}
            """;

    @Test
    void filesTheReportAndReturnsTheReference() {

        when(submission.submit(any())).thenReturn(ReportReference.of("AX-7FK3Q2"));

        var actual = mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON)
                .content(INCIDENT_BODY);

        actual.assertThat().hasStatus(201).bodyJson().extractingPath("$.reference").isEqualTo("AX-7FK3Q2");
    }

    @Test
    void requiresAuthentication() {

        var actual = mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON)
                .content(INCIDENT_BODY).with(anonymous());

        actual.assertThat().hasStatus(401);
        verify(submission, never()).submit(any());
    }

    /**
     * The trust boundary, pinned. The body rides decoy organizationId, reporterEmail and operatorSubject fields the
     * request record has no components to bind, so a future widening of the DTO cannot quietly start accepting them.
     *
     * <p>
     * Captures the actual command rather than matching on a couple of fields: comparing it against a command built only
     * from the six legitimate values means a future DTO widened to carry one of the forged fields through would fail
     * this equality, not merely go unnoticed by a narrower {@code argThat}.
     */
    @Test
    void neverAcceptsATrustedFactFromTheRequestBody() {

        when(submission.submit(any())).thenReturn(ReportReference.of("AX-7FK3Q2"));

        var forged = """
                {"category":"INCIDENT","blocking":"CRITICAL","summary":"s","detail":"d","page":"/x","browser":"b",
                 "organizationId":"org_someone_else","reporterEmail":"attacker@example.test",
                 "operatorSubject":"ops-1","permissions":["owner:everything"]}
                """;

        mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON).content(forged).assertThat()
                .hasStatus(201);

        var captor = ArgumentCaptor.forClass(SubmitReportCommand.class);
        verify(submission).submit(captor.capture());
        assertThat(captor.getValue()).isEqualTo(SubmitReportCommand.builder().category(ReportCategory.INCIDENT)
                .blocking(Blocking.CRITICAL).summary("s").detail("d").page("/x").browser("b").build());
    }

    @Test
    void anUndeliverableReportIsAFiveHundredTwoWithACode() {

        when(submission.submit(any()))
                .thenThrow(new ReportUndeliverableException("nope", new IllegalStateException("boom")));

        var actual = mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON)
                .content(INCIDENT_BODY);

        actual.assertThat().hasStatus(502).bodyJson().extractingPath("$.code").isEqualTo("REPORT_UNDELIVERABLE");
    }

    @Test
    void aSpentBudgetIsAFourTwentyNineWithRetryAfter() {

        when(submission.submit(any()))
                .thenThrow(new ReportRateLimitedException(RateLimitDecision.refused(java.time.Duration.ofSeconds(90))));

        var actual = mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON)
                .content(INCIDENT_BODY);

        actual.assertThat().hasStatus(429).hasHeader("Retry-After", "90");
        actual.assertThat().bodyJson().extractingPath("$.code").isEqualTo("REPORT_RATE_LIMITED");
    }

    /**
     * The marker is a secret, and a 502 body is the easiest place to leak one by accident. The exception carries an
     * obviously-fake marker-shaped hex string and an address-shaped {@code example.test} value in its message and
     * cause, so this test would actually notice a future change that let either leak back into the response - a bare
     * "nope"/"boom" pair proves nothing, since neither resembles what it is guarding against.
     */
    @Test
    void theUndeliverableResponseNeverCarriesTheIntakeMarkerOrAddress() {

        var marker = "0123456789abcdef0123456789abcdef";
        var address = "intake@example.test";

        when(submission.submit(any())).thenThrow(new ReportUndeliverableException("delivery to " + address + " failed",
                new IllegalStateException("marker " + marker + " rejected")));

        var actual = mvc.post().uri("/axonia/support/reports").contentType(MediaType.APPLICATION_JSON)
                .content(INCIDENT_BODY);

        actual.assertThat().bodyText().doesNotContain(marker).doesNotContain(address);

        var response = actual.exchange().getResponse();
        var headerText = response.getHeaderNames().stream().flatMap(name -> response.getHeaders(name).stream())
                .collect(java.util.stream.Collectors.joining(" "));
        assertThat(headerText).doesNotContain(marker).doesNotContain(address);
    }
}

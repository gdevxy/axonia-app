package dev.axonia.support.application;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;

import static org.assertj.core.api.Assertions.assertThat;

class ReportMailTest {

    private static final String MARKER = "0123456789abcdef0123456789abcdef";

    private static ReportContext.ReportContextBuilder context() {

        return ReportContext.builder().organizationId("org_acme").reporterSubject("sub-1").reporterName("Ada Lovelace")
                .reporterEmail("ada@acme.example").permissions(List.of("community:write", "event:write"))
                .page("/events/482").browser("Chrome 141 on macOS").buildId("2026.07.29-8c4859b");
    }

    private static ReportComposition composition(ReportCategory category, Blocking blocking,
            ReportContext reportContext) {

        return ReportComposition.builder().reference(ReportReference.of("AX-7FK3Q2")).category(category)
                .blocking(blocking).summary("Publish button blanks the page").detail("I clicked Publish. Blank.")
                .context(reportContext).to("incidents@example.test").from("reports@example.test").marker(MARKER)
                .build();
    }

    @Test
    void anIncidentSubjectCarriesTheReferenceThenTheBlockingTagThenTheSummary() {

        var mail = ReportMail.compose(composition(ReportCategory.INCIDENT, Blocking.CRITICAL, context().build()));

        assertThat(mail.subject()).isEqualTo("[AX-7FK3Q2][critical] Publish button blanks the page");
    }

    /** An enhancement has no blocking level, so it must not leave an empty bracket pair behind. */
    @Test
    void anEnhancementSubjectCarriesNoBlockingTag() {

        var mail = ReportMail.compose(composition(ReportCategory.ENHANCEMENT, null, context().build()));

        assertThat(mail.subject()).isEqualTo("[AX-7FK3Q2] Publish button blanks the page");
    }

    @Test
    void theBodyLeadsWithTheDetailThenTheContextBlockAndTheMarker() {

        var mail = ReportMail.compose(composition(ReportCategory.INCIDENT, Blocking.MAJOR, context().build()));

        assertThat(mail.body()).startsWith("I clicked Publish. Blank.").contains("Reference:    AX-7FK3Q2")
                .contains("Category:     Incident").contains("Blocking:     Major").contains("Organization: org_acme")
                .contains("Ada Lovelace <ada@acme.example>").contains("community:write, event:write")
                .contains("Page:         /events/482").contains("Build:        2026.07.29-8c4859b")
                .endsWith("axonia-intake: " + MARKER);
    }

    /** An enhancement's category line reads as `Enhancement`, the same casing the spec's worked example shows. */
    @Test
    void anEnhancementsCategoryLineIsCapitalised() {

        var mail = ReportMail.compose(composition(ReportCategory.ENHANCEMENT, null, context().build()));

        assertThat(mail.body()).contains("Category:     Enhancement");
    }

    /**
     * The {@code email} claim is nullable end to end - the identity module never guarantees one - so a reporter with
     * none on file must not turn into a literal {@code <null>} on an issue a person has to read.
     */
    @Test
    void aReporterWithNoAddressOnFileGetsAnExplicitNotice() {

        var noAddress = context().reporterEmail(null).build();

        var mail = ReportMail.compose(composition(ReportCategory.INCIDENT, Blocking.CRITICAL, noAddress));

        assertThat(mail.body()).contains("Reporter:     Ada Lovelace (no address on file)").doesNotContain("null");
    }

    @Test
    void aReplyGoesToTheReporter() {

        var mail = ReportMail.compose(composition(ReportCategory.INCIDENT, Blocking.MINOR, context().build()));

        assertThat(mail.replyTo()).isEqualTo("ada@acme.example");
    }
}

package dev.axonia.support.application.port.out;

import java.util.List;

import dev.axonia.support.application.ReportContext;

public final class StubContextAssembler {

    public static ReportContextSource ordinary() {

        return (page, browser) -> ReportContext.builder().organizationId("org_acme").reporterSubject("sub-1")
                .reporterName("Ada Lovelace").reporterEmail("ada@acme.example").permissions(List.of("community:write"))
                .page(page).browser(browser).buildId("dev").build();
    }

    private StubContextAssembler() {
    }
}

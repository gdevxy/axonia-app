package dev.axonia.support.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.axonia.support.domain.ReportCategory;
import lombok.Builder;

/**
 * One composed message, ready for a transport.
 *
 * <p>
 * The reference and the blocking tag sit in the subject rather than only the body so the downstream automation can
 * title and label the issue it creates without parsing prose. The context block is a fixed-width list because the issue
 * body it becomes is read by a person, and a ragged list of eight facts is harder to scan than an aligned one.
 */
@Builder
public record ReportMail(String to, String from, String replyTo, String subject, String body) {

    private static final String MARKER_KEY = "axonia-intake: ";

    static ReportMail compose(ReportComposition composition) {

        return ReportMail.builder().to(composition.to()).from(composition.from())
                .replyTo(composition.context().reporterEmail()).subject(subject(composition)).body(body(composition))
                .build();
    }

    private static String subject(ReportComposition composition) {

        var tag = composition.blocking() == null ? "" : "[" + composition.blocking().tag() + "]";
        return "[" + composition.reference().value() + "]" + tag + " " + composition.summary();
    }

    private static String body(ReportComposition composition) {

        var context = composition.context();
        var lines = new ArrayList<String>();
        lines.add(composition.detail());
        lines.add("");
        lines.add("--");
        lines.add(field("Reference", composition.reference().value()));
        lines.add(field("Category", categoryLabel(composition.category())));
        if (composition.blocking() != null) {
            lines.add(field("Blocking", composition.blocking().label()));
        }
        lines.add(field("Organization", context.organizationId()));
        lines.add(field("Reporter", reporterLine(context)));
        lines.add(field("Permissions", String.join(", ", context.permissions())));
        lines.add(field("Page", context.page()));
        lines.add(field("Build", context.buildId()));
        lines.add(field("Browser", context.browser()));
        lines.add(MARKER_KEY + composition.marker());
        return String.join("\n", List.copyOf(lines));
    }

    /** {@code INCIDENT} reads as {@code Incident} on the issue, matching the spec's worked example. */
    private static String categoryLabel(ReportCategory category) {

        var name = category.name().toLowerCase(Locale.ROOT);
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    /**
     * A reporter with no {@code email} claim is a real, if rare, case - the identity module never guarantees one - and
     * the triager needs to know that explicitly rather than see a literal {@code <null>}.
     */
    private static String reporterLine(ReportContext context) {

        if (context.reporterEmail() == null) {
            return context.reporterName() + " (no address on file)";
        }
        return context.reporterName() + " <" + context.reporterEmail() + ">";
    }

    private static String field(String name, String value) {

        return "%-13s %s".formatted(name + ":", value);
    }
}

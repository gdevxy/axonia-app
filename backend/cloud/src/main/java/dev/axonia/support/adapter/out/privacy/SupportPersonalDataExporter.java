package dev.axonia.support.adapter.out.privacy;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ExportFragment;
import dev.axonia.shared.api.personaldata.ExportQueries;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.PersonalDataExporter;
import lombok.RequiredArgsConstructor;

/**
 * The member's own receipts: which reports they filed, when, of what kind and whether delivery was accepted. The
 * {@code filed_by_subject_id} an older row may carry is withheld by {@link ExportQueries}' member-scope rule rather
 * than by anything written here, and by RETAIN excluding it from {@code exportedColumns()} in the first place.
 *
 * <p>
 * A receipt names no report content, so an export of it answers "what did I file" but not "what did I write". The prose
 * is in a mail and an issue this context cannot reach, which the design records as a stated limit.
 */
@Component
@RequiredArgsConstructor
public class SupportPersonalDataExporter implements PersonalDataExporter {

    private final NamedParameterJdbcTemplate jdbc;
    private final SupportPersonalDataFootprint footprint;

    @Override
    @Transactional(readOnly = true)
    public ExportFragment export(ExportScope scope) {

        return switch (scope) {
            case ExportScope.InOrganization organization -> organizationFragment(organization);
            case ExportScope.Person _ -> ExportFragment.nothing("support.json");
        };
    }

    private ExportFragment organizationFragment(ExportScope.InOrganization scope) {

        var query = ExportQueries.byOrganizationAndUser(footprint.table(SupportPersonalDataFootprint.TABLE),
                "subject_id", scope);
        var rows = jdbc.queryForList(query.sql(), query.params());
        return new ExportFragment("support.json", Map.of(SupportPersonalDataFootprint.TABLE, rows), List.of());
    }
}

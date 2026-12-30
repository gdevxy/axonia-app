package dev.axonia.departure.adapter.out.privacy;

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

@Component
@RequiredArgsConstructor
public class DeparturePersonalDataExporter implements PersonalDataExporter {

    private static final String FILE = "departure.json";

    private final NamedParameterJdbcTemplate jdbc;
    private final DeparturePersonalDataFootprint footprint;

    @Override
    @Transactional(readOnly = true)
    public ExportFragment export(ExportScope scope) {

        return switch (scope) {
            case ExportScope.InOrganization organization -> departuresIn(organization);
            case ExportScope.Person _ -> ExportFragment.nothing(FILE);
        };
    }

    private ExportFragment departuresIn(ExportScope.InOrganization scope) {

        var table = DeparturePersonalDataFootprint.ORGANIZATION_DEPARTURE;
        var query = ExportQueries.byOrganizationAndUser(footprint.table(table), DeparturePersonalDataFootprint.SUBJECT,
                scope);
        return new ExportFragment(FILE, Map.of(table, jdbc.queryForList(query.sql(), query.params())), List.of());
    }
}

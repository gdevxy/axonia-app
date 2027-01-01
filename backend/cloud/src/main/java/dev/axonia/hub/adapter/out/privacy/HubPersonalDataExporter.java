package dev.axonia.hub.adapter.out.privacy;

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
 * An invite outlives whoever created it, but authoring it is still theirs to export. So is a notice they have not seen.
 */
@Component
@RequiredArgsConstructor
public class HubPersonalDataExporter implements PersonalDataExporter {

    private final NamedParameterJdbcTemplate jdbc;
    private final HubPersonalDataFootprint footprint;

    @Override
    @Transactional(readOnly = true)
    public ExportFragment export(ExportScope scope) {

        return switch (scope) {
            case ExportScope.InOrganization organization -> organizationFragment(organization);
            case ExportScope.Person _ -> ExportFragment.nothing("hub.json");
        };
    }

    private ExportFragment organizationFragment(ExportScope.InOrganization scope) {

        return new ExportFragment("hub.json",
                Map.of(HubPersonalDataFootprint.COMMUNITY_INVITE,
                        rowsOf(HubPersonalDataFootprint.COMMUNITY_INVITE, HubPersonalDataFootprint.CREATED_BY, scope),
                        HubPersonalDataFootprint.COMPANY_SPACE_NOTICE,
                        rowsOf(HubPersonalDataFootprint.COMPANY_SPACE_NOTICE, HubPersonalDataFootprint.SUBJECT, scope)),
                List.of());
    }

    private List<Map<String, Object>> rowsOf(String table, String personColumn, ExportScope.InOrganization scope) {

        var query = ExportQueries.byOrganizationAndUser(footprint.table(table), personColumn, scope);
        return jdbc.queryForList(query.sql(), query.params());
    }
}

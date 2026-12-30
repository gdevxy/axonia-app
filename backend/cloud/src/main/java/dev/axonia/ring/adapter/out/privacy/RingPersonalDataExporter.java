package dev.axonia.ring.adapter.out.privacy;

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
 * One person's own ring. A whole Organization's export gets an empty list, because a ring belongs to no Organization.
 */
@Component
@RequiredArgsConstructor
public class RingPersonalDataExporter implements PersonalDataExporter {

    private final NamedParameterJdbcTemplate jdbc;
    private final RingPersonalDataFootprint footprint;

    @Override
    @Transactional(readOnly = true)
    public ExportFragment export(ExportScope scope) {

        var rows = scope.person().map(subject -> rowsOf(scope, subject)).orElseGet(List::of);
        return new ExportFragment("ring.json", Map.of(RingPersonalDataFootprint.PERSON_RING, rows), List.of());
    }

    private List<Map<String, Object>> rowsOf(ExportScope scope, String subject) {

        var columns = ExportQueries.columnList(footprint.table(RingPersonalDataFootprint.PERSON_RING), scope,
                RingPersonalDataFootprint.SUBJECT);
        return jdbc.queryForList("SELECT " + columns + " FROM person_ring WHERE subject = :subject",
                Map.of("subject", subject));
    }
}

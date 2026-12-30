package dev.axonia.retired.adapter.out.privacy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.ExportFragment;
import dev.axonia.shared.api.personaldata.ExportQueries;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.PersonalDataExporter;
import dev.axonia.shared.api.tenancy.SubjectScope;
import lombok.RequiredArgsConstructor;

/**
 * One person's own payment records. A whole Organization's export gets empty lists, because these rows belong to no
 * Organization.
 *
 * <p>
 * Read inside {@link SubjectScope}, because all of these tables but {@code standing} are readable by their own subject
 * alone and the export runs in an Organization's scope.
 */
@Component
@RequiredArgsConstructor
public class RetiredPaymentPersonalDataExporter implements PersonalDataExporter {

    private static final String FILE = "standing.json";

    private static final List<String> TABLES = List.of(RetiredPersonalDataFootprint.STANDING,
            RetiredPersonalDataFootprint.STANDING_CHARGE, RetiredPersonalDataFootprint.STANDING_CARD,
            RetiredPersonalDataFootprint.STANDING_ADJUSTMENT, RetiredPersonalDataFootprint.STANDING_RATE);

    /** The two tables whose {@code discount_event_id} is exported as a joined label rather than as a raw key. */
    private static final Set<String> DISCOUNT_JOINED = Set.of(RetiredPersonalDataFootprint.STANDING_CHARGE,
            RetiredPersonalDataFootprint.STANDING_RATE);

    private final NamedParameterJdbcTemplate jdbc;
    private final RetiredPersonalDataFootprint footprint;

    @Override
    public ExportFragment export(ExportScope scope) {

        return scope.person()
                .map(subject -> SubjectScope.runAs(subject, () -> fragment(table -> rows(table, scope, subject))))
                .orElseGet(() -> fragment(table -> List.of()));
    }

    private static ExportFragment fragment(Function<String, List<Map<String, Object>>> rowsOf) {

        return new ExportFragment(FILE, TABLES.stream().collect(Collectors.toMap(Function.identity(), rowsOf)),
                List.of());
    }

    private List<Map<String, Object>> rows(String table, ExportScope scope, String subject) {

        if (!DISCOUNT_JOINED.contains(table)) {
            var columns = ExportQueries.columnList(footprint.table(table), scope, RetiredPersonalDataFootprint.SUBJECT);
            return jdbc.queryForList("SELECT " + columns + " FROM " + table + " WHERE subject = :subject",
                    Map.of("subject", subject));
        }
        var columns = ExportQueries.qualifiedColumnList(footprint.table(table), scope,
                RetiredPersonalDataFootprint.SUBJECT, "t");
        var sql = "SELECT " + columns + ", de.public_label AS discount FROM " + table + " t "
                + "LEFT JOIN standing_discount_event de ON de.id = t.discount_event_id WHERE t.subject = :subject";
        return jdbc.queryForList(sql, Map.of("subject", subject));
    }
}

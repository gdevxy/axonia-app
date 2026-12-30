package dev.axonia.broker.adapter.out.privacy;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.identity.api.IdentityExportFile;
import dev.axonia.shared.api.personaldata.ExportFragment;
import dev.axonia.shared.api.personaldata.ExportQueries;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.PersonalDataExporter;
import dev.axonia.shared.api.tenancy.SubjectScope;
import lombok.RequiredArgsConstructor;

/**
 * The identity broker's part of a person's identity file, on both isolation axes: the succession links that joined a
 * member's account to an earlier arrival, rooted at an Organization, and the person's {@code platform_account}, rooted
 * at the person (V109). Both are tables of {@link IdentityExportFile#NAME}, which identity's own exporter writes too:
 * the export package merges the two into one file, so what a person reads does not depend on which module holds which
 * table.
 *
 * <p>
 * A succession link names its connection by id, so the query joins {@code sso_connection} for the display name the
 * person would recognise. The join is a {@code LEFT JOIN} carrying its own {@code organization_id} predicate: left, so
 * a link whose connection has since been deleted keeps its own facts and carries a null label; tenant-scoped, because
 * tests connect as the table owner and bypass row-level security, so an id-only join is green here and crosses tenants
 * in production.
 *
 * <p>
 * V109 scopes {@code platform_account} on {@code app.current_subject}, which a connection chooses when it is acquired,
 * and {@code ExportPackageWriter} runs every exporter inside an Organization's scope and outside any transaction. So
 * the account read enters the member's {@code SubjectScope} and acquires its own connection there, and this exporter
 * opens no transaction of its own: one would hold a connection under a scope that names no subject. The succession
 * links are one statement, so they need none either.
 *
 * <p>
 * The account answers a member's export and a {@link ExportScope.Person}'s: a whole-Organization export carries the key
 * with no rows, because an account belongs to no Organization and handing it to a tenant's administrator would answer
 * the tenant's request with a person's own data. A person's export carries the account alone, since without an
 * Organization there are no succession links to read.
 */
@Component
@RequiredArgsConstructor
public class BrokerPersonalDataExporter implements PersonalDataExporter {

    private final NamedParameterJdbcTemplate jdbc;
    private final BrokerPersonalDataFootprint footprint;

    @Override
    public ExportFragment export(ExportScope scope) {

        return switch (scope) {
            case ExportScope.InOrganization organization -> new ExportFragment(IdentityExportFile.NAME,
                    Map.of(BrokerPersonalDataFootprint.SUCCESSION_LINK, successionLinks(organization),
                            BrokerPersonalDataFootprint.PLATFORM_ACCOUNT, platformAccount(scope)),
                    List.of());
            case ExportScope.Person _ -> new ExportFragment(IdentityExportFile.NAME,
                    Map.of(BrokerPersonalDataFootprint.PLATFORM_ACCOUNT, platformAccount(scope)), List.of());
        };
    }

    private List<Map<String, Object>> successionLinks(ExportScope.InOrganization organization) {

        var columns = ExportQueries.qualifiedColumnList(footprint.table(BrokerPersonalDataFootprint.SUCCESSION_LINK),
                organization, "user_id", "ssl");
        var sql = new StringBuilder("SELECT ").append(columns).append(", sc.display_name AS connection")
                .append(" FROM sso_succession_link ssl")
                .append(" LEFT JOIN sso_connection sc ON sc.id = ssl.sso_connection_id"
                        + " AND sc.organization_id = ssl.organization_id")
                .append(" WHERE ssl.organization_id = :org");
        var params = new MapSqlParameterSource("org", organization.organizationId());
        if (organization instanceof ExportScope.OneMember member) {
            sql.append(" AND ssl.user_id = :user");
            params.addValue("user", member.userId());
        }
        return jdbc.queryForList(sql.toString(), params);
    }

    private List<Map<String, Object>> platformAccount(ExportScope scope) {

        var person = scope.person();
        if (person.isEmpty()) {
            return List.of();
        }
        var columns = ExportQueries.columnList(footprint.table(BrokerPersonalDataFootprint.PLATFORM_ACCOUNT), scope,
                BrokerPersonalDataFootprint.SUBJECT);
        return SubjectScope.runAs(person.get(),
                () -> jdbc.queryForList("SELECT " + columns + " FROM platform_account WHERE subject = :subject",
                        Map.of("subject", person.get())));
    }
}

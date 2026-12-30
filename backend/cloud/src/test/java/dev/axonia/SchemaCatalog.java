package dev.axonia;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Everything Postgres records about the {@code public} schema of one migrated database, as comparable facts grouped by
 * facet. Each query returns four text columns: owner, name, role, definition. A column's position is its rank among the
 * live columns, since a history that dropped a column leaves a gap in {@code attnum} a baseline never has.
 */
final class SchemaCatalog {

    static final String TABLES = "tables";

    static final String POLICIES = "policies";

    static final String VIEWS = "views";

    static final String ROLES = "roles";

    static final String ROLE_MEMBERSHIPS = "role memberships";

    static final String FUNCTIONS = "functions";

    static final String TRIGGERS = "triggers";

    static final String TYPES = "types";

    static final String ROWS = "rows";

    private static final String FLYWAY = "flyway_schema_history";

    private static final Map<String, String> FACETS = facets();

    private SchemaCatalog() {
    }

    static Map<String, Set<SchemaFact>> of(DedicatedPostgresContainer pg) throws SQLException {

        return of(pg, "public");
    }

    /** The same facts about another schema, such as {@code scheduler}, which Quartz owns (ADR-0009). */
    static Map<String, Set<SchemaFact>> of(DedicatedPostgresContainer pg, String schema) throws SQLException {

        var catalog = new LinkedHashMap<String, Set<SchemaFact>>();
        try (var connection = DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
                var statement = connection.createStatement()) {
            for (var facet : FACETS.entrySet()) {
                catalog.put(facet.getKey(), facts(statement, facet.getValue().replace("'public'", "'" + schema + "'")));
            }
            catalog.put(ROWS, rows(statement, schema, catalog.get(TABLES)));
        }
        return catalog;
    }

    private static Set<SchemaFact> facts(Statement statement, String sql) throws SQLException {

        var facts = new HashSet<SchemaFact>();
        try (var rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                if (!rows.getString(1).startsWith(FLYWAY)) {
                    facts.add(
                            new SchemaFact(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4)));
                }
            }
        }
        return facts;
    }

    /** The row count of each table and a digest of its rows, so a seeded row must be the same literal in both. */
    private static Set<SchemaFact> rows(Statement statement, String schema, Set<SchemaFact> tables)
            throws SQLException {

        var digests = new HashSet<SchemaFact>();
        for (var table : tables) {
            try (var rows = statement.executeQuery(
                    "SELECT count(*) || ' ' || " + "coalesce(md5(string_agg(t::text, ',' ORDER BY t::text)), '') FROM "
                            + schema + ".\"" + table.owner() + "\" t")) {
                rows.next();
                digests.add(new SchemaFact(table.owner(), table.owner(), "", rows.getString(1)));
            }
        }
        return digests;
    }

    private static Map<String, String> facets() {

        var facets = new LinkedHashMap<String, String>();
        facets.put(TABLES, """
                SELECT c.relname, c.relname, '', concat_ws(' ', 'rls=' || c.relrowsecurity,
                       'forced=' || c.relforcerowsecurity, 'persistence=' || c.relpersistence::text,
                       'options=' || coalesce(c.reloptions::text, ''), 'owner=' || c.relowner::regrole::text,
                       'replica identity=' || c.relreplident::text,
                       'partition key=' || coalesce(pg_get_partkeydef(c.oid), ''),
                       'partition bound=' || coalesce(pg_get_expr(c.relpartbound, c.oid), ''),
                       'inherits=' || coalesce((SELECT string_agg(i.inhparent::regclass::text, ',' ORDER BY i.inhseqno)
                                                  FROM pg_inherits i WHERE i.inhrelid = c.oid), ''))
                  FROM pg_class c
                 WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
                """);
        facets.put("columns", """
                SELECT c.relname, a.attname, '', concat_ws(' ',
                       'position=' || rank() OVER (PARTITION BY c.oid ORDER BY a.attnum),
                       format_type(a.atttypid, a.atttypmod), 'notnull=' || a.attnotnull,
                       'default=' || coalesce(pg_get_expr(d.adbin, d.adrelid), ''), 'identity=' || a.attidentity::text,
                       'generated=' || a.attgenerated::text, 'collation=' || a.attcollation::regcollation::text)
                  FROM pg_attribute a
                  JOIN pg_class c ON c.oid = a.attrelid
                  LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
                 WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
                   AND a.attnum > 0 AND NOT a.attisdropped
                """);
        facets.put("constraints", """
                SELECT c.relname, n.conname, '', concat_ws(' ', pg_get_constraintdef(n.oid),
                       'validated=' || n.convalidated, 'deferrable=' || n.condeferrable)
                  FROM pg_constraint n JOIN pg_class c ON c.oid = n.conrelid
                 WHERE n.connamespace = 'public'::regnamespace
                """);
        facets.put("indexes", """
                SELECT tablename::text, indexname::text, '', indexdef FROM pg_indexes WHERE schemaname = 'public'
                """);
        facets.put(POLICIES, """
                SELECT tablename::text, policyname::text, array_to_string(roles, ','), concat_ws(' ', permissive, cmd,
                       'using=' || coalesce(qual, ''), 'check=' || coalesce(with_check, ''))
                  FROM pg_policies WHERE schemaname = 'public'
                """);
        facets.put(TRIGGERS, """
                SELECT c.relname, t.tgname, '',
                       concat_ws(' ', pg_get_triggerdef(t.oid), 'enabled=' || t.tgenabled::text)
                  FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid
                 WHERE NOT t.tgisinternal AND c.relnamespace = 'public'::regnamespace
                """);
        facets.put("table grants", """
                SELECT c.relname, a.privilege_type, a.grantee::regrole::text, 'grantable=' || a.is_grantable
                  FROM pg_class c CROSS JOIN LATERAL aclexplode(c.relacl) a
                 WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p', 'v', 'm')
                """);
        facets.put("column grants", """
                SELECT c.relname, t.attname || ' ' || a.privilege_type, a.grantee::regrole::text,
                       'grantable=' || a.is_grantable
                  FROM pg_attribute t JOIN pg_class c ON c.oid = t.attrelid
                 CROSS JOIN LATERAL aclexplode(t.attacl) a
                 WHERE c.relnamespace = 'public'::regnamespace
                """);
        facets.put("sequences", """
                SELECT o.relname, s.relname, '', concat_ws(' ', a.attname, format_type(q.seqtypid, NULL),
                       'start=' || q.seqstart, 'increment=' || q.seqincrement, 'min=' || q.seqmin,
                       'max=' || q.seqmax, 'cache=' || q.seqcache, 'cycle=' || q.seqcycle,
                       'last=' || coalesce((SELECT p.last_value::text FROM pg_sequences p
                                             WHERE p.schemaname = 'public' AND p.sequencename = s.relname), ''))
                  FROM pg_sequence q
                  JOIN pg_class s ON s.oid = q.seqrelid
                  JOIN pg_depend d ON d.classid = 'pg_class'::regclass AND d.objid = s.oid
                       AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')
                  JOIN pg_class o ON o.oid = d.refobjid
                  JOIN pg_attribute a ON a.attrelid = o.oid AND a.attnum = d.refobjsubid
                 WHERE s.relnamespace = 'public'::regnamespace
                """);
        facets.put("sequence grants", """
                SELECT coalesce(o.relname, s.relname), s.relname || ' ' || x.privilege_type,
                       x.grantee::regrole::text, ''
                  FROM pg_class s
                  LEFT JOIN pg_depend d ON d.classid = 'pg_class'::regclass AND d.objid = s.oid
                       AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')
                  LEFT JOIN pg_class o ON o.oid = d.refobjid
                 CROSS JOIN LATERAL aclexplode(s.relacl) x
                 WHERE s.relnamespace = 'public'::regnamespace AND s.relkind = 'S'
                """);
        facets.put("sequences no column owns", """
                SELECT s.relname, s.relname, '', ''
                  FROM pg_class s
                 WHERE s.relnamespace = 'public'::regnamespace AND s.relkind = 'S'
                   AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.classid = 'pg_class'::regclass
                                      AND d.objid = s.oid AND d.deptype IN ('a', 'i'))
                """);
        facets.put("comments", """
                SELECT c.relname, coalesce(a.attname, ''), '', d.description
                  FROM pg_description d
                  JOIN pg_class c ON c.oid = d.objoid AND d.classoid = 'pg_class'::regclass
                  LEFT JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = d.objsubid AND d.objsubid > 0
                 WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
                """);
        facets.put(VIEWS, """
                SELECT c.relname, c.relname, '', concat_ws(' ', pg_get_viewdef(c.oid),
                       'options=' || coalesce(c.reloptions::text, ''), 'owner=' || c.relowner::regrole::text)
                  FROM pg_class c WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('v', 'm')
                """);
        facets.put(ROLES, """
                SELECT r.rolname, r.rolname, r.rolname, concat_ws(',', r.rolcanlogin, r.rolsuper, r.rolinherit,
                       r.rolcreaterole, r.rolcreatedb, r.rolbypassrls, r.rolreplication, r.rolconnlimit)
                  FROM pg_roles r WHERE r.rolname LIKE 'axonia\\_%'
                """);
        facets.put(ROLE_MEMBERSHIPS, """
                SELECT g.rolname, m.rolname, m.rolname, concat_ws(' ', 'admin=' || a.admin_option,
                       'inherit=' || a.inherit_option, 'set=' || a.set_option)
                  FROM pg_auth_members a
                  JOIN pg_roles g ON g.oid = a.roleid
                  JOIN pg_roles m ON m.oid = a.member
                 WHERE g.rolname LIKE 'axonia\\_%' OR m.rolname LIKE 'axonia\\_%'
                """);
        facets.put("role settings", """
                SELECT r.rolname, CASE WHEN s.setdatabase = 0 THEN 'every database' ELSE 'this database' END,
                       r.rolname, array_to_string(s.setconfig, ',')
                  FROM pg_db_role_setting s JOIN pg_roles r ON r.oid = s.setrole
                 WHERE r.rolname LIKE 'axonia\\_%'
                   AND s.setdatabase IN (0, (SELECT d.oid FROM pg_database d WHERE d.datname = current_database()))
                """);
        facets.put("schema grants", """
                SELECT n.nspname, a.privilege_type, a.grantee::regrole::text, ''
                  FROM pg_namespace n CROSS JOIN LATERAL aclexplode(n.nspacl) a WHERE n.nspname = 'public'
                """);
        facets.put("default privileges", """
                SELECT concat_ws(' ', d.defaclrole::regrole::text,
                       coalesce(d.defaclnamespace::regnamespace::text, ''), d.defaclobjtype::text), a.privilege_type,
                       a.grantee::regrole::text, 'grantable=' || a.is_grantable
                  FROM pg_default_acl d CROSS JOIN LATERAL aclexplode(d.defaclacl) a
                """);
        facets.put(FUNCTIONS, """
                SELECT p.proname, pg_get_function_identity_arguments(p.oid), '', concat_ws(' ',
                       CASE WHEN p.prokind IN ('f', 'p') THEN pg_get_functiondef(p.oid)
                            ELSE p.prokind::text || ' ' || p.prosrc END,
                       'owner=' || p.proowner::regrole::text, 'acl=' || coalesce(p.proacl::text, ''))
                  FROM pg_proc p WHERE p.pronamespace = 'public'::regnamespace
                """);
        facets.put(TYPES, """
                SELECT t.typname, t.typname, '', concat_ws(' ', t.typtype::text,
                       (SELECT string_agg(e.enumlabel, ',' ORDER BY e.enumsortorder) FROM pg_enum e
                         WHERE e.enumtypid = t.oid),
                       CASE WHEN t.typtype = 'd' THEN concat_ws(' ', format_type(t.typbasetype, t.typtypmod),
                            'notnull=' || t.typnotnull, 'default=' || coalesce(t.typdefault, ''),
                            (SELECT string_agg(pg_get_constraintdef(n.oid), ' ' ORDER BY n.conname)
                               FROM pg_constraint n WHERE n.contypid = t.oid)) END,
                       CASE WHEN t.typtype = 'r' THEN (SELECT format_type(r.rngsubtype, NULL) FROM pg_range r
                                                        WHERE r.rngtypid = t.oid) END,
                       'owner=' || t.typowner::regrole::text)
                  FROM pg_type t WHERE t.typnamespace = 'public'::regnamespace AND t.typtype IN ('e', 'd', 'r')
                """);
        facets.put("extensions", "SELECT e.extname, e.extname, '', e.extversion FROM pg_extension e");
        return facets;
    }
}

SELECT facet, owner, name, role, definition FROM (
    SELECT 'table' AS facet, c.relname::text AS owner, c.relname::text AS name, '' AS role,
           concat_ws(' ', 'rls=' || c.relrowsecurity::text, 'forced=' || c.relforcerowsecurity::text,
                     'persistence=' || c.relpersistence::text, 'options=' || coalesce(c.reloptions::text, '')) AS definition
      FROM pg_class c
     WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
    UNION ALL
    SELECT 'column', c.relname::text, a.attname::text, '',
           concat_ws(' ', 'position=' || (rank() OVER (PARTITION BY c.oid ORDER BY a.attnum))::text,
                     format_type(a.atttypid, a.atttypmod), 'notnull=' || a.attnotnull::text,
                     'default=' || coalesce(pg_get_expr(d.adbin, d.adrelid), ''), 'identity=' || a.attidentity::text,
                     'generated=' || a.attgenerated::text, 'collation=' || a.attcollation::regcollation::text)
      FROM pg_attribute a
      JOIN pg_class c ON c.oid = a.attrelid
      LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
     WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p') AND a.attnum > 0 AND NOT a.attisdropped
    UNION ALL
    SELECT 'constraint', c.relname::text, n.conname::text, '',
           concat_ws(' ', pg_get_constraintdef(n.oid), 'validated=' || n.convalidated::text,
                     'deferrable=' || n.condeferrable::text)
      FROM pg_constraint n JOIN pg_class c ON c.oid = n.conrelid
     WHERE n.connamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'index', tablename::text, indexname::text, '', indexdef FROM pg_indexes WHERE schemaname = 'public'
    UNION ALL
    SELECT 'policy', tablename::text, policyname::text, array_to_string(roles, ','),
           concat_ws(' ', permissive, cmd, 'using=' || coalesce(qual, ''), 'check=' || coalesce(with_check, ''))
      FROM pg_policies WHERE schemaname = 'public'
    UNION ALL
    SELECT 'trigger', c.relname::text, t.tgname::text, '', pg_get_triggerdef(t.oid)
      FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid
     WHERE NOT t.tgisinternal AND c.relnamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'view', c.relname::text, c.relname::text, '', pg_get_viewdef(c.oid)
      FROM pg_class c WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('v', 'm')
    UNION ALL
    SELECT 'function', p.proname::text, pg_get_function_identity_arguments(p.oid), '', p.prosrc
      FROM pg_proc p WHERE p.pronamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'type', t.typname::text, t.typname::text, '', t.typtype::text
      FROM pg_type t WHERE t.typnamespace = 'public'::regnamespace AND t.typtype IN ('e', 'd', 'r')
    UNION ALL
    SELECT 'sequence', s.relname::text, s.relname::text, '',
           concat_ws(' ', format_type(q.seqtypid, NULL), 'start=' || q.seqstart::text,
                     'increment=' || q.seqincrement::text, 'min=' || q.seqmin::text, 'max=' || q.seqmax::text,
                     'cache=' || q.seqcache::text, 'cycle=' || q.seqcycle::text,
                     'last=' || coalesce((SELECT p.last_value::text FROM pg_sequences p
                                           WHERE p.schemaname = 'public' AND p.sequencename = s.relname), ''),
                     'owned by=' || coalesce((SELECT o.relname || '.' || a.attname
                                                FROM pg_depend d
                                                JOIN pg_class o ON o.oid = d.refobjid
                                                JOIN pg_attribute a ON a.attrelid = o.oid AND a.attnum = d.refobjsubid
                                               WHERE d.classid = 'pg_class'::regclass AND d.objid = s.oid
                                                 AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')), ''))
      FROM pg_sequence q JOIN pg_class s ON s.oid = q.seqrelid
     WHERE s.relnamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'comment', c.relname::text, coalesce(a.attname::text, ''), '', d.description
      FROM pg_description d
      JOIN pg_class c ON c.oid = d.objoid AND d.classoid = 'pg_class'::regclass
      LEFT JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = d.objsubid AND d.objsubid > 0
     WHERE c.relnamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'relation grant', c.relname::text, a.privilege_type, a.grantee::regrole::text, c.relkind::text
      FROM pg_class c CROSS JOIN LATERAL aclexplode(c.relacl) a
     WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p', 'S', 'v', 'm')
    UNION ALL
    SELECT 'column grant', c.relname::text, t.attname::text || ' ' || a.privilege_type, a.grantee::regrole::text, ''
      FROM pg_attribute t JOIN pg_class c ON c.oid = t.attrelid CROSS JOIN LATERAL aclexplode(t.attacl) a
     WHERE c.relnamespace = 'public'::regnamespace
    UNION ALL
    SELECT 'default privilege', d.defaclobjtype::text, a.privilege_type, a.grantee::regrole::text, ''
      FROM pg_default_acl d CROSS JOIN LATERAL aclexplode(d.defaclacl) a
    UNION ALL
    SELECT 'schema grant', n.nspname::text, a.privilege_type, a.grantee::regrole::text, ''
      FROM pg_namespace n CROSS JOIN LATERAL aclexplode(n.nspacl) a
     WHERE n.nspname = 'public'
    UNION ALL
    SELECT 'role', r.rolname::text, r.rolname::text, r.rolname::text,
           concat_ws(',', r.rolcanlogin::text, r.rolsuper::text, r.rolinherit::text, r.rolcreaterole::text,
                     r.rolcreatedb::text, r.rolbypassrls::text, r.rolreplication::text)
      FROM pg_roles r
     WHERE r.rolname LIKE 'axonia\_%'
) facts
 WHERE owner NOT LIKE 'flyway_schema_history%' AND name NOT LIKE 'flyway_schema_history%'
 ORDER BY 1, 2, 3, 4, 5;

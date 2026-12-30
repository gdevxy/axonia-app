-- communication_outbox flattened a message and its recipients into one table, so template and the whole facts blob
-- repeated once per recipient. An organization-wide fan-out makes that one copy of the facts per employee. Worse,
-- communication_outbox_once carried no organization_id: harmless only because every subject_ref so far is a globally
-- unique session id. A period key such as '2026-Q2' is identical in every tenant, so one person in two organizations
-- would have had their second message silently swallowed by ON CONFLICT DO NOTHING.

CREATE TABLE public.communication_message (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id character varying(255) NOT NULL,
    message_type    character varying(32)  NOT NULL,
    subject_ref     character varying(255) NOT NULL,
    template        character varying(255) NOT NULL,
    facts           jsonb NOT NULL,
    created_at      timestamp with time zone NOT NULL,
    updated_at      timestamp with time zone NOT NULL,
    version         bigint NOT NULL,
    CONSTRAINT communication_message_once UNIQUE (organization_id, message_type, subject_ref)
);

-- organization_id is carried on the delivery too, denormalized on purpose: RLS and the claim predicate must both
-- resolve a row's tenant without joining, and claim's inner SELECT is the hottest query in this module.
CREATE TABLE public.communication_delivery (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id   character varying(255) NOT NULL,
    message_id        bigint NOT NULL REFERENCES public.communication_message (id),
    user_id           character varying(255) NOT NULL,
    status            character varying(16)  NOT NULL,
    attempts          integer NOT NULL DEFAULT 0,
    claimed_at        timestamp with time zone,
    sent_at           timestamp with time zone,
    suppressed_reason text,
    created_at        timestamp with time zone NOT NULL,
    updated_at        timestamp with time zone NOT NULL,
    version           bigint NOT NULL,
    CONSTRAINT communication_delivery_once UNIQUE (message_id, user_id)
);

INSERT INTO public.communication_message
    (organization_id, message_type, subject_ref, template, facts, created_at, updated_at, version)
SELECT DISTINCT ON (organization_id, message_type, subject_ref)
       organization_id, message_type, subject_ref, template, facts, created_at, updated_at, 0
  FROM public.communication_outbox
 ORDER BY organization_id, message_type, subject_ref, id;

INSERT INTO public.communication_delivery
    (organization_id, message_id, user_id, status, attempts, claimed_at, sent_at, suppressed_reason,
     created_at, updated_at, version)
SELECT o.organization_id, m.id, o.user_id, o.status, o.attempts, o.claimed_at, o.sent_at, o.suppressed_reason,
       o.created_at, o.updated_at, o.version
  FROM public.communication_outbox o
  JOIN public.communication_message m
    ON m.organization_id = o.organization_id
   AND m.message_type = o.message_type
   AND m.subject_ref = o.subject_ref;

-- The drop is irreversible and no test database has ever migrated a non-empty outbox, so the backfill is checked
-- rather than trusted. The two inserts above are lossless by construction - the delivery insert joins every source
-- row to exactly one message row on the same three columns the message rows were deduplicated by - but "by
-- construction" is an argument, and this runs once, against live production data. Postgres runs DDL inside the
-- transaction Flyway opens, so a mismatch aborts the migration with the source table still there.
DO $$
DECLARE source_rows bigint; copied_rows bigint;
BEGIN
  SELECT count(*) INTO source_rows FROM public.communication_outbox;
  SELECT count(*) INTO copied_rows FROM public.communication_delivery;
  IF source_rows <> copied_rows THEN
    RAISE EXCEPTION 'outbox backfill copied % of % rows', copied_rows, source_rows;
  END IF;
END $$;

DROP TABLE public.communication_outbox;

-- The same partial index V29 introduced, on the table that now holds status: an ordered id scan pre-filtered to the
-- three claimable statuses, with literal values so the planner can prove the partial index matches once pgjdbc
-- switches to a server-side prepared statement.
CREATE INDEX communication_delivery_claimable
    ON public.communication_delivery (id)
 WHERE status IN ('PENDING', 'FAILED', 'SENDING');

CREATE INDEX communication_delivery_by_message
    ON public.communication_delivery (message_id);

ALTER TABLE public.communication_message ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.communication_delivery ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.communication_message
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

CREATE POLICY organization_isolation ON public.communication_delivery
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

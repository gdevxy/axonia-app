-- The outbox's idempotency guarantee (spec Decision 5): a sender's call fans out to one row per recipient, and the
-- unique constraint below on (message_type, subject_ref, user_id) makes it structurally impossible to send the same
-- message to the same person twice, whatever a producer does on a redeploy or a re-run. Rows carry user_id, never an
-- address - the address is resolved from identity at send time, keeping the outbox's ADR-0017 footprint thin. There is
-- no release_at: a producer only ever inserts work that is already due, so a row is by definition ready to send.
CREATE TABLE public.communication_outbox (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id   character varying(255) NOT NULL,
    message_type      character varying(32)  NOT NULL,
    subject_ref       character varying(255) NOT NULL,
    user_id           character varying(255) NOT NULL,
    template          character varying(255) NOT NULL,
    facts             jsonb NOT NULL,
    status            character varying(16)  NOT NULL,
    attempts          integer NOT NULL DEFAULT 0,
    claimed_at        timestamp with time zone,
    sent_at           timestamp with time zone,
    suppressed_reason text,
    created_at        timestamp with time zone NOT NULL,
    updated_at        timestamp with time zone NOT NULL,
    version           bigint NOT NULL,
    CONSTRAINT communication_outbox_once UNIQUE (message_type, subject_ref, user_id)
);

-- claim's inner SELECT scans exactly this index: an ordered id scan pre-filtered to PENDING, so "ORDER BY id ...
-- LIMIT :batch" can stop at the first batchSize matches instead of scanning and sorting every pending row. No
-- organization_id column: claim has no organization_id predicate (it is a deliberately cross-tenant sweep query),
-- so a leading organization_id column would never be used and would only widen the index for no benefit.
CREATE INDEX communication_outbox_pending
    ON public.communication_outbox (id)
 WHERE status = 'PENDING';

ALTER TABLE public.communication_outbox ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.communication_outbox
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

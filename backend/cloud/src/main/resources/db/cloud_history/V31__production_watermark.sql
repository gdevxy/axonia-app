-- Spec Decision 7: a producer claims due ∈ (watermark, now] and advances the watermark to now in the same
-- transaction that enqueued the work. One row per (organization_id, producer_key) - four producer_key values today,
-- one per arm: session-upcoming, session-wrap-up, session-awaiting-close-1d, session-awaiting-close-7d (hyphens,
-- matching the Java constants that write them - never underscores, which is what MessageType.code() uses instead).
-- No release_at-shaped column here: produced_through IS the watermark, read as the exclusive lower bound of the
-- next claim and overwritten (never appended to) on every successful produce.
CREATE TABLE public.communication_production_watermark (
    organization_id  character varying(255) NOT NULL,
    producer_key     character varying(64)  NOT NULL,
    produced_through timestamp with time zone NOT NULL,
    updated_at       timestamp with time zone NOT NULL,
    version          bigint NOT NULL,
    PRIMARY KEY (organization_id, producer_key)
);

ALTER TABLE public.communication_production_watermark ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.communication_production_watermark
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

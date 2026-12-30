-- A talk that was never proposed carries its own subject.
-- The expertise graph is learned from tags, and until now only a topic could carry them, so a slot
-- backfilled from another tool (never proposed, no topic) taught the graph nothing about who knows what.
--
-- Mirrors topic_tag exactly: same column widths, same composite primary key, same cascade. Both are read
-- the same way by the same graph, so both are shaped the same way.
--
-- No RLS policy, deliberately: topic_tag has none either, and neither do event_slot / event_slot_presenter.
-- These are children of an aggregate whose root (topic, community_session) carries the organization_id and
-- the organization_isolation policy; they hold no organization_id of their own to filter on.
CREATE TABLE public.event_slot_tag (
    slot_id bigint NOT NULL,
    tag character varying(50) NOT NULL
);

ALTER TABLE ONLY public.event_slot_tag
    ADD CONSTRAINT event_slot_tag_pkey PRIMARY KEY (slot_id, tag);

ALTER TABLE ONLY public.event_slot_tag
    ADD CONSTRAINT event_slot_tag_slot_id_fkey FOREIGN KEY (slot_id) REFERENCES public.event_slot(id) ON DELETE CASCADE;

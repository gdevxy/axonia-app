-- Action items: an operational work item is a third TopicKind (ACTION), reusing the topic backlog.
-- Three nullable, kind-specific columns hang off the existing topic aggregate root, which already
-- carries organization_id + the organization_isolation RLS policy, so no new policy is needed.
--
--   assignee_user_id  the member the work is dispatched to (the owner). NULL = unassigned.
--   due_date          an advisory target date. NULL = no due date. Never enforced.
--   origin_session_id the session an action point was raised at (captured as follow-up). NULL = raised directly.
ALTER TABLE public.topic ADD COLUMN assignee_user_id character varying(255);
ALTER TABLE public.topic ADD COLUMN due_date date;
ALTER TABLE public.topic ADD COLUMN origin_session_id bigint;

ALTER TABLE ONLY public.topic
    ADD CONSTRAINT topic_origin_session_id_fkey FOREIGN KEY (origin_session_id)
    REFERENCES public.community_session(id) ON DELETE SET NULL;

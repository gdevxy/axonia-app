--- Move every ACTION topic into its own aggregate. The primary key is PRESERVED, and that is
--- load-bearing rather than tidiness: the expertise graph stores SourceType.ACTION_ITEM signals keyed on
--- this id, so re-keying would dangle every credit an action item has ever earned, silently, with no gate
--- that notices.
---
--- No now() anywhere: created_at and updated_at are carried across from the source rows.
INSERT INTO public.action_item (id, organization_id, community_id, title, description, raised_by_user_id,
                                assignee_user_id, due_date, origin_session_id, checkpoint_session_id,
                                outcome, created_at, updated_at, version)
SELECT t.id, t.organization_id, t.community_id, t.title, t.description, t.proposer_user_id,
       t.assignee_user_id, t.due_date, t.origin_session_id, NULL,
       CASE WHEN t.status = 'DONE' THEN 'DONE' ELSE 'OPEN' END,
       t.created_at, t.updated_at, t.version
FROM public.topic t
WHERE t.kind = 'ACTION';

INSERT INTO public.action_item_tag (action_item_id, tag)
SELECT tt.topic_id, tt.tag
FROM public.topic_tag tt
JOIN public.topic t ON t.id = tt.topic_id
WHERE t.kind = 'ACTION';

--- The same floor V105 set, recomputed now that the backfill has inserted its rows. setval is absolute,
--- not a high-water mark: COALESCE(max(action_item.id), 0) + 1 alone would lower the sequence back under
--- V105's offset, to 1 on any database holding no ACTION topics at all. This statement runs before the
--- DELETE below, so MAX(topic.id) is still the pre-delete maximum here.
SELECT setval('public.action_item_id_seq',
              GREATEST((SELECT COALESCE(MAX(id), 0) FROM public.topic),
                       (SELECT COALESCE(MAX(id), 0) FROM public.action_item)) + 1,
              false);

--- A slot may still point at one of these rows. Clear the pointer before deleting, so the foreign key
--- holds and the slot survives as an empty one rather than cascading away a section's structure.
UPDATE public.event_slot SET topic_id = NULL
WHERE topic_id IN (SELECT id FROM public.topic WHERE kind = 'ACTION');

DELETE FROM public.topic_tag WHERE topic_id IN (SELECT id FROM public.topic WHERE kind = 'ACTION');
DELETE FROM public.topic_vote WHERE topic_id IN (SELECT id FROM public.topic WHERE kind = 'ACTION');
DELETE FROM public.topic WHERE kind = 'ACTION';

--- Only ever populated for ACTION.
ALTER TABLE public.topic DROP COLUMN assignee_user_id;
ALTER TABLE public.topic DROP COLUMN due_date;
ALTER TABLE public.topic DROP COLUMN origin_session_id;

--- action_item preserves topic ids at backfill time (V106), and the expertise graph keys
--- SourceType.ACTION_ITEM signals on that id. A freshly issued action_item id that collides with an
--- existing topic id would silently overwrite the credit that topic earned. Advance past every topic id,
--- not only the ACTION ones, so no new id can ever collide with one the backfill will later carry over.
SELECT setval('public.action_item_id_seq',
              GREATEST((SELECT COALESCE(MAX(id), 0) FROM public.topic),
                       (SELECT COALESCE(MAX(id), 0) FROM public.action_item)) + 1,
              false);

-- While V155 was being released, the previous version still wrote rings to standing and erased people from it.
-- A ring copied by V155 whose person has been erased since is one that erasure missed.
DELETE FROM public.person_ring ring
WHERE NOT EXISTS (SELECT 1 FROM public.standing WHERE standing.subject = ring.subject)
  AND ring.created_at < (SELECT installed_on AT TIME ZONE current_setting('TimeZone')
                         FROM public.flyway_schema_history
                         WHERE version = '155');

-- A ring changed there after the copy is the one its person chose last.
UPDATE public.person_ring ring
SET ring = standing.ring, updated_at = standing.updated_at
FROM public.standing
WHERE standing.subject = ring.subject
  AND standing.updated_at > ring.updated_at;

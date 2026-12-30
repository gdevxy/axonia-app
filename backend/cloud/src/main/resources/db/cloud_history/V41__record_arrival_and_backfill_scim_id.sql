-- Every user must publish a non-empty SCIM id (RFC 7643 3.1). Rows created by the just-in-time sign-in path
-- never had one, so they were unmatchable by a provisioning job - the rest of this migration backfills that
-- and makes the absence unrepresentable. But scim_id IS NULL was also the only signal PeopleSql used to tell
-- a first-sign-in person apart from an SCIM-synced one, and the backfill below destroys it. So arrival is
-- captured explicitly, as its own column.
ALTER TABLE identity_user
    ADD COLUMN arrival character varying(20) NOT NULL DEFAULT 'SYNCED';

ALTER TABLE identity_user
    ADD CONSTRAINT identity_user_arrival_values CHECK (arrival IN ('FIRST_SIGN_IN', 'SYNCED'));

-- One statement over one snapshot: arrival is derived from scim_id's pre-backfill nullness and scim_id is
-- backfilled in the same UPDATE, so the two can never be run in the order that would read every row as SYNCED.
-- updated_at is deliberately untouched: a data migration is not a user change.
UPDATE identity_user
   SET arrival = CASE WHEN scim_id IS NULL THEN 'FIRST_SIGN_IN' ELSE 'SYNCED' END,
       scim_id = coalesce(scim_id, gen_random_uuid()::text);

ALTER TABLE identity_user ALTER COLUMN scim_id SET NOT NULL;

-- The step-1 DEFAULT only existed to satisfy adding a NOT NULL column to a table that already had rows; it is
-- not a value any future insert should ever fall back on. Drop it so an insert that forgets to stamp arrival
-- fails loudly (NOT NULL violation) instead of silently landing every future row as SYNCED.
ALTER TABLE identity_user ALTER COLUMN arrival DROP DEFAULT;

-- The partial predicate on the scim uniqueness index can no longer exclude a row now that the column is NOT
-- NULL. Left in place it reads as though a null scim_id were still a thing this table allows.
DROP INDEX uq_identity_user_organization_scim;

CREATE UNIQUE INDEX uq_identity_user_organization_scim
    ON identity_user USING btree (organization_id, scim_id);

-- One directory group per (organization, reconciliation key). The key is what every GROUP role binding
-- resolves through, so a second group carrying a key an account already has is not a cosmetic duplicate: a
-- SCIM create that lands one splits the group's membership in two, and half the members silently stop
-- resolving the role bound to that key. The column carried only a NON-UNIQUE index, so nothing refused it.
--
-- Dedupe rule: within one (organization_id, reconciliation_key) the lowest id SURVIVES. That is the group the
-- account has had all along, the one every already-written membership and every resolved role binding was
-- built against. Members of a losing duplicate are RE-POINTED at the survivor rather than dropped, because a
-- member row is the person's real membership and deleting it would revoke a role somebody holds today.
--
-- Exactly ONE row moves per (survivor, member), the earliest one, and only when the survivor does not already
-- carry that member. uq_directory_group_member is enforced per row as the UPDATE runs, not at its end, so a
-- member sitting on two different losers - an account with three duplicates, where someone joined after the
-- first duplicate stopped receiving pushes - aborts the whole migration the moment the second row lands on the
-- survivor. Restricting the moved set to one row per member is what makes that unrepresentable rather than
-- merely unlikely. Every row left behind states a membership the survivor now has, and goes with its group
-- below through the ON DELETE CASCADE on directory_group_member.
WITH movable AS (
    SELECT DISTINCT ON (keep.id, m.user_scim_id) m.id AS member_id, keep.id AS keep_id
      FROM public.directory_group_member m
      JOIN public.directory_group loser ON loser.id = m.group_id
      JOIN LATERAL (SELECT min(g.id) AS id
                      FROM public.directory_group g
                     WHERE g.organization_id = loser.organization_id
                       AND g.reconciliation_key = loser.reconciliation_key) keep ON keep.id < loser.id
     WHERE NOT EXISTS (SELECT 1
                         FROM public.directory_group_member kept
                        WHERE kept.organization_id = m.organization_id
                          AND kept.group_id = keep.id
                          AND kept.user_scim_id = m.user_scim_id)
     ORDER BY keep.id, m.user_scim_id, m.id
)
UPDATE public.directory_group_member m
   SET group_id = movable.keep_id
  FROM movable
 WHERE m.id = movable.member_id;

DELETE FROM public.directory_group a
 USING public.directory_group b
 WHERE a.organization_id = b.organization_id
   AND a.reconciliation_key = b.reconciliation_key
   AND a.id > b.id;

DROP INDEX idx_directory_group_organization_reckey;

ALTER TABLE public.directory_group
    ADD CONSTRAINT uq_directory_group_organization_reckey UNIQUE (organization_id, reconciliation_key);

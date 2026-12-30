-- Whether a synced directory group is one an administrator meant, or one a provisioning
-- credential minted (AX-05).
--
-- A SCIM client chooses its own externalId, and a GROUP role binding matches on exactly that
-- value. A holder of scim:write who does not hold role:assign could therefore push a group whose
-- reconciliation key equals one an Owner-bound GROUP binding is already waiting on, add itself as
-- a member, and inherit the role. The provisioning credential became a way into any authority
-- somebody had pre-bound.
--
-- Refusing the push outright is not an option: binding a role to a group before the directory
-- pushes it is how enterprise onboarding actually goes, and that order has to keep working. So the
-- write is held rather than refused. A group whose key a role binding already names is created
-- with a null confirmed_at, confers nothing while it stays null, and needs one role:assign holder
-- to say it is the group they meant.
--
-- Backfilled from created_at rather than left null: every existing group was provisioned before
-- this rule existed, and starting them all unconfirmed would take every group-conferred role away
-- on deploy. created_at is copied instead of stamping now() so the backfilled value stays a fact
-- about the row rather than a fact about when the migration happened; this is the one place a
-- timestamp is written outside the application's Clock.
--
-- ADD COLUMN IF NOT EXISTS and WHERE confirmed_at IS NULL make the script replayable, which is how
-- the migration test seeds pre-migration rows and runs the real thing. On the first run every row
-- is null, so the clause changes nothing. Afterwards it is what stops a replay from rewriting a
-- real confirmation - the moment an administrator vouched for a group - back to created_at.
--
-- It does NOT, and cannot, tell a row this task's guard is holding from a pre-rule row: both carry
-- a null confirmed_at, which is the whole point of the column. Nothing here replays a versioned
-- migration, so that is theoretical; do not reach for this script to repair data.
ALTER TABLE directory_group
    ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ;

UPDATE directory_group
   SET confirmed_at = created_at
 WHERE confirmed_at IS NULL;

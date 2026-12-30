-- The three columns that stored an image's address. Nothing has read or written them since the release before this
-- one: an address is minted from the key beside each (avatar_media_key, avatar_override_key, image_key) when it is
-- read. See docs/adr/0053-media-is-served-by-the-backend-from-private-storage.md.
--
-- That release keeps serving while this runs, and none of its statements changes result type when a column goes: every
-- read names its columns, and with KeyReturningPostgresDialect an insert that generates its key returns that key alone.
-- Without that dialect such an insert returns every column, and one pgjdbc has prepared on the server fails once on
-- each connection.
--
-- V118's trigger and its function read avatar_url and avatar_override_url, so they go before those two columns: left in
-- place, the function would fail every avatar update once the columns are gone.
--
-- No index, constraint, view, policy or column grant names any of the columns, and dropping a column rewrites nothing.
-- From here on no release older than the previous one can run against this schema.

-- Give up after five seconds for each lock rather than wait behind a long transaction: a waiting exclusive lock request
-- holds up every read of its table behind it. identity_user is read by every signed-in request, so it is locked last
-- and never held while this waits for reaction_definition.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.reaction_definition
    DROP COLUMN image_url;

DROP TRIGGER trg_identity_user_retire_avatar_address ON public.identity_user;
DROP FUNCTION public.identity_user_retire_avatar_address();

ALTER TABLE public.identity_user
    DROP COLUMN avatar_url,
    DROP COLUMN avatar_override_url;

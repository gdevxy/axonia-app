-- A reaction's image address and a member's avatar addresses are no longer stored: they are minted from image_key,
-- avatar_media_key and avatar_override_key when they are read.
-- See docs/adr/0053-media-is-served-by-the-backend-from-private-storage.md.
--
-- image_url stays until the next migration drops it, so the release still serving while this one deploys, and a
-- rollback to it, find the column they read and write. It is NOT NULL, and an insert that no longer names it needs
-- a value. The empty string is that value: the release before this one renders it as a reaction without an image,
-- where a null would fail its response.
--
-- identity_user.avatar_url and identity_user.avatar_override_url are nullable already and need no default. They need
-- the trigger below instead. This release changes and clears the keys without touching the addresses, and deletes the
-- object the previous key named. The release before this one, still serving during the deploy or back after a
-- rollback, reads the addresses: a stale one would show it a deleted picture, and a removed own picture as still the
-- member's own. The trigger clears an address whenever its key changes in a statement that does not also set that
-- address, so that release shows initials instead. Its own writes set key and address together and keep the address.
-- V119 drops the trigger and its function before it drops the columns.

-- Give up after five seconds rather than wait behind a long transaction: a waiting exclusive lock request holds up
-- every read of reaction_definition, and of identity_user for the trigger, behind it.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.reaction_definition
    ALTER COLUMN image_url SET DEFAULT '';

CREATE OR REPLACE FUNCTION public.identity_user_retire_avatar_address() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.avatar_media_key IS DISTINCT FROM OLD.avatar_media_key
       AND NEW.avatar_url IS NOT DISTINCT FROM OLD.avatar_url THEN
        NEW.avatar_url := NULL;
    END IF;
    IF NEW.avatar_override_key IS DISTINCT FROM OLD.avatar_override_key
       AND NEW.avatar_override_url IS NOT DISTINCT FROM OLD.avatar_override_url THEN
        NEW.avatar_override_url := NULL;
    END IF;
    RETURN NEW;
END
$$;

DROP TRIGGER IF EXISTS trg_identity_user_retire_avatar_address ON public.identity_user;
CREATE TRIGGER trg_identity_user_retire_avatar_address
    BEFORE UPDATE OF avatar_media_key, avatar_override_key ON public.identity_user
    FOR EACH ROW EXECUTE FUNCTION public.identity_user_retire_avatar_address();

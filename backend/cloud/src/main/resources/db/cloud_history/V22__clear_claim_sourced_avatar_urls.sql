-- Every avatar_url written from a token's picture claim points at a host axonia does not control, so a member's
-- browser fetches it from that host on every page view. The avatar pipeline now mirrors those bytes into our own
-- storage instead, and a mirrored row is exactly one with avatar_media_key set.
--
-- Clearing the rest here rather than waiting for each member's next sign-in is what lets the content security policy
-- ship with a tight img-src on the same day: after this runs, no third-party avatar URL exists to be blocked.
-- Affected members show initials until their next sign-in re-mirrors them, which is a matter of hours for an active
-- member and is self-healing for everyone else.
UPDATE identity_user
SET avatar_url = NULL,
    avatar_etag = NULL,
    avatar_synced_at = NULL
WHERE avatar_media_key IS NULL
  AND avatar_url IS NOT NULL;

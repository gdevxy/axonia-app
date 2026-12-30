-- A member's own avatar, beside the mirrored one rather than replacing it: the mirror keeps
-- syncing underneath so that clearing an override lands on a current photo, not a stale one.
-- See docs/adr/0031-a-member-may-override-their-mirrored-avatar.md.
ALTER TABLE identity_user
    ADD COLUMN avatar_override_key text,
    ADD COLUMN avatar_override_url text;

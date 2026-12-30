-- The account people drill-down (design: docs/superpowers/specs/2026-07-25-account-people-drill-down-design.md).
--
-- Three unrelated-looking changes that serve one screen:
--
-- 1. last_seen_at is a REAL last-seen signal. Until now the only recency column was updated_at,
--    which SCIM syncs and avatar syncs also bump, so a person who never signed in could read as
--    freshly active. It is written by the JIT provisioning path, which already runs on every
--    authenticated request under a ten-minute debounce. Deliberately NOT backfilled from
--    updated_at: that value is exactly the lie being removed, and copying it forward would bake
--    it in permanently. Rows predating this column read as "not recorded" until their owner next
--    signs in.
--
-- 2. directory_group / directory_group_member complete the back-office read role. Group-derived
--    role provenance joins identity_user.scim_id -> directory_group_member.user_scim_id, which is
--    the only path that reaches a person who has been provisioned but never signed in.
--
-- 3. The display_name index matches the existing lower(email) one so exact and prefix lookups on
--    either half of the search box are indexed. A contains-search ('%term%') still scans, but it
--    scans inside one organization only.

ALTER TABLE public.identity_user ADD COLUMN last_seen_at timestamp with time zone;

GRANT SELECT ON public.directory_group, public.directory_group_member TO axonia_backoffice_read;

CREATE POLICY backoffice_read ON public.directory_group
    FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.directory_group_member
    FOR SELECT TO axonia_backoffice_read USING (true);

CREATE INDEX idx_identity_user_organization_display_name
    ON public.identity_user USING btree (organization_id, lower((display_name)::text));

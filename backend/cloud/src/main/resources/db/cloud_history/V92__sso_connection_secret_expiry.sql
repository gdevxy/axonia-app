-- When an OIDC connection's client secret stops working, as the administrator who minted it stated it
-- (credential lifecycle, slice 4: docs/superpowers/specs/2026-09-06-sso-credential-lifecycle-design.md).
--
-- A stated date rather than one read from Microsoft Graph, and that is a deliberate trade rather than a
-- shortcut. passwordCredentials[].endDateTime would be authoritative and need no human, but reaching it
-- requires Application.Read.All, which reads EVERY app registration in the tenant. Per ADR-0014 the
-- Axonia-Graph app deliberately holds only GroupMember.Read.All and ProfilePhoto.Read.All. A stated date
-- that is occasionally stale beats a consent screen that gets declined.
--
-- Three states, not two, because a secret that never expires is a real thing rather than an omission:
-- Okta and Keycloak-as-IdP both issue them. A single nullable date would make an administrator type a
-- fiction and would then have the product warn about a lapse that will never come.
--
-- The CHECK is the point of the pair. Without it a row could claim DATED and hold no date, or hold a
-- date it does not claim, and every reader downstream - the console, the warning sweep, the expired-
-- credential message - would have to decide which half to believe.
--
-- UNKNOWN is the default and every existing row takes it, which is exactly true of them: nothing has ever
-- asked. That population only shrinks, because from here a secret cannot be set without stating one of
-- the other two.
--
-- No new GRANT: axonia_backoffice_read holds a table-level SELECT (V14), which covers columns added later
-- and is what the operator view in slice 5 reads through.

ALTER TABLE public.sso_connection
    ADD COLUMN oidc_secret_expiry character varying(32) NOT NULL DEFAULT 'UNKNOWN',
    ADD COLUMN oidc_secret_expires_at timestamp with time zone,
    ADD CONSTRAINT sso_connection_secret_expiry_agrees_with_its_date
        CHECK ((oidc_secret_expiry = 'DATED') = (oidc_secret_expires_at IS NOT NULL));

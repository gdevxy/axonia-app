-- Two corrections to V110.
--
-- 1. enterprise_only_membership counts an enterprise membership only while it is active.
--
-- A person SCIM-deprovisioned by their enterprise keeps an inactive identity_user row there. They are no
-- longer its workforce, so if they come to axonia on their own they are a platform person like any other.
-- V110's view still named them: the backfill skipped them and closing their former enterprise erased their
-- account. Now the view, the Members read model and the sign-in writer share one meaning of enterprise-only:
-- an ACTIVE enterprise membership and no active hub one.
--
-- V110's comment said the view "reads through identity_user's organization_isolation policy". It reads past
-- it: a view runs with its owner's rights, and the owner bypasses row-level security, which is the intent.
--
-- CREATE OR REPLACE VIEW keeps the view's privileges, so V110's REVOKE from axonia_app and GRANT to
-- axonia_communication_read still hold; PlatformAccountRlsTest pins both.
--
-- 2. platform_account_backfill becomes a leased claim instead of a completion marker behind an advisory lock.
--
-- The advisory lock was a session lock, so the run held one pooled connection for the whole Keycloak walk. A
-- run now claims the row with one conditional write: started_at is its lease, and completed_at says it
-- finished. A claim succeeds when the row is absent, or not completed and its lease has expired. No connection
-- is held across the walk.

CREATE OR REPLACE VIEW public.enterprise_only_membership AS
SELECT membership.user_id AS subject, membership.organization_id
  FROM public.identity_user membership
  JOIN public.organization enterprise ON enterprise.id = membership.organization_id AND enterprise.kind = 'ENTERPRISE'
 WHERE membership.user_id IS NOT NULL
   AND membership.active
   AND NOT EXISTS (SELECT 1
                     FROM public.identity_user hub_membership
                     JOIN public.organization hub ON hub.id = hub_membership.organization_id AND hub.kind = 'HUB'
                    WHERE hub_membership.user_id = membership.user_id
                      AND hub_membership.active);

ALTER TABLE public.platform_account_backfill ADD COLUMN started_at timestamp with time zone;
UPDATE public.platform_account_backfill SET started_at = completed_at;
ALTER TABLE public.platform_account_backfill ALTER COLUMN started_at SET NOT NULL;
ALTER TABLE public.platform_account_backfill ALTER COLUMN completed_at DROP NOT NULL;

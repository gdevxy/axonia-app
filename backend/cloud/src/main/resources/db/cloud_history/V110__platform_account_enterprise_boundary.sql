-- Two things V109's platform_account needs to stay what it claims to be: a person on axonia outside a tenant.
--
-- 1. enterprise_only_membership: every ENTERPRISE membership of a person who holds no active HUB membership.
--
-- An enterprise's workforce is its data, not axonia's, and it leaves with the enterprise when the account is
-- closed. So the Keycloak backfill must not record such a person as an account, and closing an enterprise
-- erases the accounts of its members left with nothing on axonia outside it. Both questions cross
-- Organizations, and axonia_app, pinned to one app.current_org, sees one Organization's identity_user rows at
-- a time.
--
-- Answered by a view rather than by a grant on identity_user. A view runs with its owner's rights, so it reads
-- through identity_user's organization_isolation policy, and the role it is granted to learns the answer and
-- nothing else: no email, no name, no row of a person with a hub. The alternative, a column grant plus a
-- permissive policy on identity_user for axonia_communication_read, would hand that role every person's
-- memberships of every Organization.
--
-- Granted to axonia_communication_read alone, the tenant-discovery role ADR-0027 keeps as the single
-- privileged-read primitive. V1's ALTER DEFAULT PRIVILEGES gives axonia_app DML on every new relation, a view
-- included, and through this view that would read across every tenant; it is taken back.
--
-- 2. platform_account_backfill: the one row that says the Keycloak backfill has completed.
--
-- Once it has, every later start skips the backfill; the sign-in writer keeps platform_account current after
-- that. A run that fails records nothing, and the next start tries again. Not organization- or subject-scoped,
-- so RLS stays off and no policy is written, following billing_webhook_event (V46): there is no
-- app.current_org or app.current_subject on the startup path to key one on. It holds no personal data.

CREATE VIEW public.enterprise_only_membership AS
SELECT membership.user_id AS subject, membership.organization_id
  FROM public.identity_user membership
  JOIN public.organization enterprise ON enterprise.id = membership.organization_id AND enterprise.kind = 'ENTERPRISE'
 WHERE membership.user_id IS NOT NULL
   AND NOT EXISTS (SELECT 1
                     FROM public.identity_user hub_membership
                     JOIN public.organization hub ON hub.id = hub_membership.organization_id AND hub.kind = 'HUB'
                    WHERE hub_membership.user_id = membership.user_id
                      AND hub_membership.active);

REVOKE ALL ON public.enterprise_only_membership FROM axonia_app;
GRANT SELECT ON public.enterprise_only_membership TO axonia_communication_read;

CREATE TABLE public.platform_account_backfill (
    id boolean DEFAULT true NOT NULL,
    completed_at timestamp with time zone NOT NULL,
    CONSTRAINT platform_account_backfill_single_row CHECK (id)
);

ALTER TABLE ONLY public.platform_account_backfill
    ADD CONSTRAINT platform_account_backfill_pkey PRIMARY KEY (id);

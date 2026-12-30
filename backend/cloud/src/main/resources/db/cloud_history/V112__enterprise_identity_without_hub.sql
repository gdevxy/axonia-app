-- enterprise_identity_without_hub: every person with an ENTERPRISE identity_user row, active or not, and no active
-- HUB row. What the Keycloak backfill of platform_account (V109) skips.
--
-- V111 narrowed enterprise_only_membership to ACTIVE enterprise rows, and that stays the rule for what is excluded
-- and erased: the Members list, the enterprise sign-in erase and the enterprise close. The backfill cannot use it.
-- A SCIM delete only sets identity_user.active = false; the Keycloak user stays enabled and keeps its Organization
-- membership. So the realm cannot tell a deprovisioned employee from a person who signed up alone, and under
-- V111's view the first backfill would record every former employee of every enterprise as a platform person,
-- listed in Members and never erased. The backfill therefore treats any enterprise identity as workforce, as the
-- sign-in writer does while Keycloak still lists the person in the enterprise.
--
-- Same shape and privileges as V110's view: it runs with its owner's rights and reads past identity_user's
-- row-level security, so it is granted to axonia_communication_read alone and taken back from axonia_app, whose
-- V1 default privileges would otherwise hand every tenant a cross-tenant list. PlatformAccountRlsTest pins both.

CREATE VIEW public.enterprise_identity_without_hub AS
SELECT DISTINCT membership.user_id AS subject
  FROM public.identity_user membership
  JOIN public.organization enterprise ON enterprise.id = membership.organization_id AND enterprise.kind = 'ENTERPRISE'
 WHERE membership.user_id IS NOT NULL
   AND NOT EXISTS (SELECT 1
                     FROM public.identity_user hub_membership
                     JOIN public.organization hub ON hub.id = hub_membership.organization_id AND hub.kind = 'HUB'
                    WHERE hub_membership.user_id = membership.user_id
                      AND hub_membership.active);

REVOKE ALL ON public.enterprise_identity_without_hub FROM axonia_app;
GRANT SELECT ON public.enterprise_identity_without_hub TO axonia_communication_read;

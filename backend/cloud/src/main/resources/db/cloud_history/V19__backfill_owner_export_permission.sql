-- Backfills organization:export onto every enterprise Organization's system Owner role.
--
-- Permission.ORGANIZATION_EXPORT (Task 20 of the data-subject-rights plan) was added to the Permission
-- catalog after AccessSeeder had already write-once-seeded every existing enterprise Organization's
-- Owner role with the catalog as it stood at that Organization's creation. AccessSeeder never re-seeds
-- an existing role when the catalog grows, so an Owner's "full control of the organization" promise
-- silently stopped being true for the whole-Organization export the instant this permission shipped.
-- Caught only by driving the real /admin/data-export page as an enterprise Owner: the same account
-- that already held sso:write and scim:write inexplicably saw "You don't have access to this."
--
-- Scoped to system Owner roles of ENTERPRISE organizations only: a hub's Owner must never hold this
-- (Permission.applicableTo(HUB) excludes it), and a customer's own custom roles are deliberately left
-- alone - this repairs the one role AccessSeeder itself promises completeness for, not a role a tenant
-- curated by hand.
INSERT INTO public.role_permission (role_id, permission)
SELECT r.id, 'organization:export'
FROM public.role r
JOIN public.organization o ON o.id = r.organization_id
WHERE r.system = true
  AND r.slug = 'owner'
  AND o.kind = 'ENTERPRISE'
  AND NOT EXISTS (
      SELECT 1 FROM public.role_permission rp
      WHERE rp.role_id = r.id AND rp.permission = 'organization:export'
  );

-- Backfills reaction:read and reaction:write onto every existing Organization's system Owner role.
--
-- AccessSeeder grants an Owner permissionsFor(kind) - the catalog as it stood the moment that
-- Organization was created - and never re-seeds an existing role when the catalog grows. So an Owner's
-- "full control" promise silently stops being true for each new permission, the gap V19 and V44 both
-- had to repair. A freshly created Organization needs nothing here; every one that already exists does.
--
-- Unlike V44 this is NOT scoped to ENTERPRISE: both permissions are applicable to a hub, because a hub
-- curates its own reaction vocabulary the same way. Custom roles a tenant built by hand are left alone
-- deliberately - this repairs the one role AccessSeeder itself promises completeness for.
INSERT INTO public.role_permission (role_id, permission)
SELECT r.id, p.permission
FROM public.role r
CROSS JOIN (VALUES ('reaction:read'), ('reaction:write')) AS p(permission)
WHERE r.system = true
  AND r.slug = 'owner'
  AND NOT EXISTS (
      SELECT 1 FROM public.role_permission rp
      WHERE rp.role_id = r.id AND rp.permission = p.permission
  );

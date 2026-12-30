-- Backfills communication:write onto every role that already holds organization:write.
--
-- A role's permissions are MATERIALIZED ROWS, written once by AccessSeeder at the organization's creation from the
-- Permission catalog as it stood that day, and never revisited when the catalog grows. So adding communication:write
-- to the catalog reaches nobody who already exists. The organization-wide mail kill switch moves off
-- organization:write in this same change, which without this backfill would silently strip it from every current
-- Owner and from every custom role a tenant built to hold it - no error anywhere, just a 403 for the people who had
-- always been allowed to use it.
--
-- Behaviour-preserving by construction: exactly the roles that can silence mail today can silence it tomorrow, and no
-- role gains anything it did not already have.
--
-- Unlike V19's enterprise-only export backfill this one is deliberately blind to the organization's kind and to
-- whether the role is a system one: the kill switch governs hub mail too, and a custom role a customer curated to
-- hold organization:write could silence mail yesterday.
INSERT INTO public.role_permission (role_id, permission)
SELECT role_id, 'communication:write'
  FROM public.role_permission
 WHERE permission = 'organization:write'
ON CONFLICT (role_id, permission) DO NOTHING;

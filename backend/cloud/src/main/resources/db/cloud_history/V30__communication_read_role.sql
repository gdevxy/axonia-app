-- The communication sweep's narrow cross-Organization read role (roadmap 0047 Task 15, spec "the sweep" step 1).
--
-- Step 1 of every sweep tick discovers which organizations exist at all - a read RLS makes impossible for
-- axonia_app: a connection with no app.current_org GUC set sees zero rows everywhere, silently, exactly as
-- EnterpriseProvisioner's javadoc documents. axonia_communication_read is granted SELECT on exactly
-- organization.id and organization.lifecycle_state and nothing else - the one cross-tenant read this feature
-- performs. lifecycle_state lets OrganizationIds filter to ACTIVE only: OrganizationLifecycleFilter already
-- refuses every HTTP request for a SUSPENDED or CLOSED organization, and mail is the one surface that filter
-- cannot reach, so the sweep must apply the same rule itself rather than keep mailing a tenant the product has
-- otherwise shut off.
--
-- Crossing RLS is done with an explicit permissive SELECT policy scoped TO this role (the same recipe V14 used
-- for axonia_backoffice_read), not BYPASSRLS: BYPASSRLS is grantable only by a superuser, and the deployment
-- owner deliberately has CREATEROLE only. Without this policy the table's own organization_isolation policy -
-- which carries no TO clause, so it binds every role including this one - would leave this role seeing zero
-- rows too, just like axonia_app: a permissive policy with no matching TO-scoped counterpart fails closed, not
-- open. GRANT SELECT (id) alone is not enough; RLS still applies underneath a column grant.

DO $do$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'axonia_communication_read') THEN
    CREATE ROLE axonia_communication_read LOGIN PASSWORD '${communication-read-password}';
  END IF;
END
$do$;

GRANT USAGE ON SCHEMA public TO axonia_communication_read;
GRANT SELECT (id, lifecycle_state) ON public.organization TO axonia_communication_read;

CREATE POLICY communication_read ON public.organization FOR SELECT TO axonia_communication_read USING (true);

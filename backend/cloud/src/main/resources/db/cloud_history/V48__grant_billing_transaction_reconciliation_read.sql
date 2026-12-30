-- Reconciliation's cross-Organization read on billing_transaction (roadmap 0053 Task 10, "the
-- daily tick").
--
-- The reconciliation half of the tick asks the provider about every not-yet-PAID transaction
-- across every Organization, before any Organization scope exists to read it - the identical
-- shape as OrganizationIds' own read on organization, and for the identical reason: axonia_app
-- carries no app.current_org GUC at this point in the tick, RLS fails closed for it, and a query
-- issued through that role would see zero rows everywhere rather than every open transaction.
--
-- Routing the read through axonia_communication_read instead - the tenant-discovery role V30
-- created and V45 already widened for OrganizationIds#ofKind - reuses ADR-0027's one shared
-- privileged-read primitive rather than opening a second cross-tenant hole. As TenantDiscoveryPool
-- documents, the role's name predates it becoming shared infrastructure; this is its second
-- caller.
--
-- Column-level, matching V30/V45's own grants, not BYPASSRLS or a table-level GRANT. state is
-- needed only because Postgres checks column privileges for every column referenced anywhere in a
-- statement - including the WHERE clause - and the reconciliation query filters
-- WHERE state <> 'PAID'.

GRANT SELECT (organization_id, period_start, provider_transaction_id, state)
    ON public.billing_transaction TO axonia_communication_read;

CREATE POLICY communication_read ON public.billing_transaction
    FOR SELECT TO axonia_communication_read USING (true);

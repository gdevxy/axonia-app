-- Reconciliation's cross-SUBJECT read on standing_charge (roadmap 0061, "renewal and reconciliation,
-- per person").
--
-- The same shape as V48's read on billing_transaction, one isolation axis over. The renewal tick asks
-- the provider about every charge that is not yet terminal, across every person, before any one
-- person's scope exists to read it. axonia_app carries no app.current_subject GUC at that point,
-- standing_charge's subject_isolation policy fails closed for it, and a query issued through that role
-- returns zero rows every time rather than every open charge - so the whole reconciliation half would
-- be a silent no-op in production while every test stayed green, because jdbc:tc connects as the table
-- owner and bypasses RLS by ownership.
--
-- Routing through axonia_communication_read - the tenant-discovery role V30 created and V45, V48 and
-- V54 already reused - keeps ADR-0027's single privileged-read primitive rather than opening a second
-- cross-tenant hole. As TenantDiscoveryPool documents, the role's name predates it becoming shared
-- infrastructure. This is its fourth caller and its first on the person axis.
--
-- Column-level, matching V30/V45/V48/V54, not BYPASSRLS and not a table-level GRANT. The grant is
-- exactly what OpenStandingCharges selects and filters on, and nothing else: it can see that a charge
-- is open and which term it is, and it cannot see what anybody was charged. state is granted only
-- because Postgres checks column privileges for every column referenced anywhere in a statement,
-- the WHERE clause included - and omitting one fails only in production, where it aborts the whole
-- tick. StandingRlsStackIsolationTest connects as this role against its own container to prove it.

GRANT SELECT (subject, idempotency_key, provider_transaction_id, state)
    ON public.standing_charge TO axonia_communication_read;

CREATE POLICY communication_read ON public.standing_charge
    FOR SELECT TO axonia_communication_read USING (true);

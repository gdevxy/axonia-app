-- Correlating an adjustment webhook to an Organization (roadmap 0057).
--
-- Paddle's adjustment.created and adjustment.updated payloads carry no custom_data. Every other event
-- axonia handles resolves its tenant from data.custom_data.organization_id; these two cannot, so the
-- only usable key is customer_id, and turning that into an Organization is a cross-Organization read
-- performed before any scope exists.
--
-- Identical shape and identical reason to V48's read on billing_transaction: axonia_app carries no
-- app.current_org GUC at this point, RLS fails closed for it, and a query issued through that role
-- would see zero rows rather than the one row it needs. Routing through axonia_communication_read -
-- the tenant-discovery role V30 created, V45 widened and V48 already reused - keeps ADR-0027's single
-- privileged-read primitive rather than opening a second cross-tenant hole.
--
-- Column-level, matching V30/V45/V48. provider_customer_id is granted because the lookup filters on
-- it, and as V48 records, Postgres checks column privileges for every column referenced anywhere in a
-- statement, the WHERE clause included. Omitting it fails only in production: jdbc:tc connects as the
-- table owner and bypasses these checks entirely.

GRANT SELECT (organization_id, provider_customer_id)
    ON public.billing_customer TO axonia_communication_read;

CREATE POLICY communication_read ON public.billing_customer
    FOR SELECT TO axonia_communication_read USING (true);

-- Widens axonia_communication_read's column grant on public.organization to include kind
-- (roadmap 0052, "the commercial model").
--
-- V30 granted this role SELECT (id, lifecycle_state) alone: the communication sweep's one
-- cross-tenant read never needed anything else. ADR-0027 made OrganizationIds the one shared
-- privileged discovery primitive every scheduled job reuses, and the billing sweep is now a
-- second caller through that same role and pool. OrganizationIds#ofKind filters
-- WHERE kind = :kind, and Postgres checks column privileges for every column referenced
-- anywhere in a statement - including the WHERE clause - so that query fails with
-- "permission denied for table organization" without this grant. Nothing before this migration
-- ever asked for kind, so nothing ever noticed.
--
-- kind is what lets billing ask for the enterprise set by name, instead of inferring hub-ness
-- from a missing plan row: see V43's header and BillingSweep's javadoc for why that inference
-- is exactly what the design forbids. Column-level, matching V30's existing grant, not
-- BYPASSRLS or a table-level GRANT: this role stays containable to exactly the columns its
-- callers need and no more.

GRANT SELECT (kind) ON public.organization TO axonia_communication_read;

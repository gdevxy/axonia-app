-- Detecting a Keycloak alias that two Organizations both hold (AX-02 containment).
--
-- Keycloak identity provider aliases are realm-global, but uq_sso_connection_alias is unique per
-- (organization_id, keycloak_idp_alias) only. Rows created before new aliases were namespaced by their
-- Organization can therefore carry the same bare alias in two Organizations at once, and every ownership
-- check the application can make passes for both of them, because both really do own a row carrying it.
-- The only way to see it is to ask whether any OTHER Organization holds the alias, from inside the caller's
-- own scope.
--
-- Same shape and same reason as V48 and V54: axonia_app is pinned to one app.current_org, RLS hides the
-- other Organization's row from it, and the check issued through that role would answer "sole holder" every
-- time while every test stayed green. Routing through axonia_communication_read - the tenant-discovery role
-- V30 created and V45, V48 and V54 reused - keeps ADR-0027's single privileged-read primitive rather than
-- opening a second cross-tenant hole.
--
-- Column-level, matching V30/V45/V48/V54. Both columns are granted because the lookup names both in its
-- WHERE clause, and as V48 records, Postgres checks column privileges for every column referenced anywhere
-- in a statement. Omitting one fails only in production: jdbc:tc connects as the table owner and bypasses
-- these checks entirely. The policy is granted alongside for the reason V30 sets out at length:
-- sso_connection's organization_isolation policy carries no TO clause, so it binds this role too, and a
-- column grant with no TO-scoped policy under it fails closed rather than open.
--
-- No global unique index on keycloak_idp_alias is added. If duplicates already exist in production such a
-- migration would fail on deploy, and resolving one means deleting and recreating a connection, which
-- orphans its federated_identity links and signs its users out - an operator decision, not an automated
-- migration. The audit query and the resolution procedure are in docs/dev/sso-alias-collision-runbook.md.

GRANT SELECT (organization_id, keycloak_idp_alias)
    ON public.sso_connection TO axonia_communication_read;

CREATE POLICY communication_read ON public.sso_connection
    FOR SELECT TO axonia_communication_read USING (true);

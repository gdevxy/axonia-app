-- Retention for a succession's match record (roadmap 0073 follow-up). The rows are personal data and stop being
-- actionable once matching has been over for a while; the number they amounted to does not, so it is kept here and
-- the rows are deleted. Null means the rows are still live: every count reads them directly.
--
-- No new GRANT: axonia_app holds a table-level SELECT/INSERT/UPDATE/DELETE on sso_connection (V1), and a
-- table-level privilege covers a column added later, so the sweep can write this one. It is deliberately
-- outside axonia_communication_read's reach, whose grant here is column-level (V79) and names only
-- organization_id and keycloak_idp_alias. axonia_backoffice_read holds a table-level SELECT (V14), which
-- covers columns added later for the same reason axonia_app's does.
ALTER TABLE public.sso_connection
    ADD COLUMN succession_matched_total bigint;

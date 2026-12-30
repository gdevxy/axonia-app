-- Back-office cross-Organization read role + append-only operator audit log
-- (design: docs/superpowers/specs/2026-07-23-operator-back-office-design.md).
--
-- axonia_backoffice_read is the single privileged read path in the system: SELECT over exactly
-- the tables the back-office window aggregates, plus INSERT on its own audit table. Crossing RLS
-- is done with explicit per-table SELECT policies scoped TO this role (permissive policies OR
-- together), not with a BYPASSRLS role attribute: BYPASSRLS is grantable only by a superuser,
-- and the deployment owner deliberately has CREATEROLE only. The effect is tighter anyway - the
-- role can read the listed tables and nothing else. axonia_app is untouched and stays
-- fail-closed cross-org.

DO $do$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'axonia_backoffice_read') THEN
    CREATE ROLE axonia_backoffice_read LOGIN PASSWORD '${backoffice-read-password}';
  END IF;
END
$do$;

GRANT USAGE ON SCHEMA public TO axonia_backoffice_read;
GRANT SELECT ON public.organization, public.communities, public.identity_user, public.memberships,
    public.sso_connection, public.scim_token, public.role, public.role_binding
    TO axonia_backoffice_read;

CREATE POLICY backoffice_read ON public.organization FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.communities FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.identity_user FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.memberships FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.sso_connection FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.scim_token FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.role FOR SELECT TO axonia_backoffice_read USING (true);
CREATE POLICY backoffice_read ON public.role_binding FOR SELECT TO axonia_backoffice_read USING (true);

-- Vendor-side, cross-org by nature: deliberately NOT RLS-scoped, and not reachable by the app role.
CREATE TABLE public.backoffice_audit_event (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamp with time zone NOT NULL,
    operator_subject character varying(255) NOT NULL,
    operator_email character varying(320),
    action character varying(64) NOT NULL,
    target_organization_id character varying(255),
    target_detail jsonb,
    outcome character varying(16) NOT NULL,
    error_code character varying(64)
);

CREATE INDEX backoffice_audit_event_occurred_at_idx ON public.backoffice_audit_event (occurred_at DESC);

-- V1's ALTER DEFAULT PRIVILEGES auto-granted axonia_app DML on this new table; take it back.
REVOKE ALL ON public.backoffice_audit_event FROM axonia_app;

-- SELECT + INSERT only: append-only is a database guarantee, not a code convention.
-- (An identity column needs no separate sequence grant, unlike serial.)
GRANT SELECT, INSERT ON public.backoffice_audit_event TO axonia_backoffice_read;

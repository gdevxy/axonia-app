-- The back office is gone (ADR-0067), and its records and its database role go with it.
DROP TABLE public.backoffice_audit_event;
DROP TABLE public.impersonation_session;

ALTER ROLE axonia_backoffice_read NOLOGIN;
-- The owner may administer the role it created and still not hold its privileges, which DROP OWNED asks for.
GRANT axonia_backoffice_read TO CURRENT_USER;
-- Takes every grant and every policy made for this role alone.
DROP OWNED BY axonia_backoffice_read;

-- A role belongs to the whole server: another database on it may still grant to this one.
DO $$
BEGIN
    DROP ROLE axonia_backoffice_read;
EXCEPTION WHEN dependent_objects_still_exist THEN
    RAISE WARNING 'axonia_backoffice_read can no longer log in, but another database still refers to it';
END
$$;

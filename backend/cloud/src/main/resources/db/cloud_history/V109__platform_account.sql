-- One row per person who has ever signed in to axonia, whether or not they belong to any organization.
--
-- identity_user cannot hold this: it is keyed and isolated by organization, and a person who signs in
-- and joins nothing has no organization to be provisioned into. Until this table, such a person existed
-- only in Keycloak, and the operator back-office could not find them.
--
-- Isolated by app.current_subject for writes, following standing (V63): an account is a person on
-- axonia, not on a tenant. No organization_id and no OrganizationDataPurger: closing an Organization
-- never reaches it. Erasing the person does (AccountErasure).
--
-- email and display_name are personal data (ERASE): the latest values the person signed in with.
-- first_seen_at is when axonia first saw them; for an account backfilled from Keycloak it is the
-- Keycloak creation time.

CREATE TABLE public.platform_account (
    subject character varying(255) NOT NULL,
    email character varying(255),
    display_name character varying(255),
    first_seen_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.platform_account
    ADD CONSTRAINT platform_account_pkey PRIMARY KEY (subject);

ALTER TABLE public.platform_account ENABLE ROW LEVEL SECURITY;

CREATE POLICY platform_account_subject_isolation ON public.platform_account
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

GRANT SELECT ON public.platform_account TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.platform_account
    FOR SELECT TO axonia_backoffice_read USING (true);

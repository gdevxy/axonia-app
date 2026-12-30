--- One person's one onboarding path, and the ordered steps it froze at assignment.
---
--- Isolated by app.current_subject rather than app.current_org, following standing (V63): a person is
--- onboarded to axonia, not to a tenant. In a self-serve hub the community IS the organization, so an
--- org-scoped row would re-onboard somebody every time they joined another hub.
---
--- Unlike standing, reads are subject-scoped too. Nobody but the owner ever sees this: no surface in the
--- product shows one person's onboarding to another, which is the same argument standing_charge makes (V64).
---
--- anchor_organization_id and anchor_community_id are plain columns, not foreign keys: a reference from the
--- subject plane into an org-scoped table would cross the isolation boundary. They are held for the record
--- and for the idempotency of assignment; every route a step needs is already frozen on the step itself.
--- Named anchor_* rather than organization_id on purpose, so no convention that keys on organization_id
--- mistakes this for an org-scoped table.
---
--- No organization_id and no OrganizationDataPurger, deliberately, exactly as standing argues: a path
--- outlives any one hub, so closing an Organization must never reach it. A frozen route can therefore go
--- dead; the step still ticks on visit and the path closes, which is bounded because a path is one-shot.

CREATE TABLE public.onboarding_path (
    subject character varying(255) NOT NULL,
    variant character varying(16) NOT NULL,
    community_slug character varying(255) NOT NULL,
    anchor_organization_id character varying(255) NOT NULL,
    anchor_community_id bigint NOT NULL,
    closed_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.onboarding_path
    ADD CONSTRAINT onboarding_path_pkey PRIMARY KEY (subject);

CREATE TABLE public.onboarding_step (
    subject character varying(255) NOT NULL,
    ordinal integer NOT NULL,
    step_key character varying(64) NOT NULL,
    route character varying(512) NOT NULL,
    detail character varying(255),
    visited_at timestamp with time zone
);

ALTER TABLE ONLY public.onboarding_step
    ADD CONSTRAINT onboarding_step_pkey PRIMARY KEY (subject, ordinal);

--- The composite primary key leads on subject, so this foreign key is already indexed and
--- ForeignKeyIndexGuardTest is satisfied without a second index.
ALTER TABLE ONLY public.onboarding_step
    ADD CONSTRAINT fk_onboarding_step_path FOREIGN KEY (subject)
    REFERENCES public.onboarding_path(subject) ON DELETE CASCADE;

ALTER TABLE public.onboarding_path ENABLE ROW LEVEL SECURITY;

CREATE POLICY onboarding_path_subject_isolation ON public.onboarding_path
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

ALTER TABLE public.onboarding_step ENABLE ROW LEVEL SECURITY;

CREATE POLICY onboarding_step_subject_isolation ON public.onboarding_step
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

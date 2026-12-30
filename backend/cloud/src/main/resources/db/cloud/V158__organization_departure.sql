-- Who is out of an Organization, removed by an Owner or gone by choice, until they are back.
CREATE TABLE public.organization_departure (
    organization_id character varying(255)   NOT NULL,
    subject         character varying(255)   NOT NULL,
    reason          character varying(16)    NOT NULL,
    departed_at     timestamp with time zone NOT NULL,
    -- Whether the identity provider still has to be told.
    identity_pending boolean                 NOT NULL DEFAULT true,
    CONSTRAINT organization_departure_pkey PRIMARY KEY (organization_id, subject),
    CONSTRAINT organization_departure_reason_check CHECK (reason IN ('REMOVED', 'LEFT')),
    CONSTRAINT organization_departure_organization_fk FOREIGN KEY (organization_id)
        REFERENCES public.organization (id) ON DELETE CASCADE
);

CREATE INDEX organization_departure_subject_idx ON public.organization_departure (subject);

ALTER TABLE public.organization_departure ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.organization_departure
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- A person sees where they are out, which is what hides those Organizations from them everywhere.
CREATE POLICY organization_departure_subject_read ON public.organization_departure FOR SELECT
    USING (((subject)::text = current_setting('app.current_subject'::text, true)));

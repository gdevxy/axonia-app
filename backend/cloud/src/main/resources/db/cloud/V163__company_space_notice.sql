-- Who still has to be told that their community belongs to a company now. Written when a community is converted, one
-- row for everybody who stays, and gone once they have seen it or left.
CREATE TABLE public.company_space_notice (
    organization_id character varying(255)   NOT NULL,
    subject         character varying(255)   NOT NULL,
    community_name  character varying(255)   NOT NULL,
    created_at      timestamp with time zone NOT NULL,
    CONSTRAINT company_space_notice_pkey PRIMARY KEY (organization_id, subject),
    CONSTRAINT company_space_notice_organization_fk FOREIGN KEY (organization_id)
        REFERENCES public.organization (id) ON DELETE CASCADE
);

ALTER TABLE public.company_space_notice ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.company_space_notice
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- Curator verdict "these two tags are legitimately different, stop suggesting them".
-- Org-scoped like expertise_tag_alias; tags stored order-normalized (tag_low <= tag_high).
CREATE TABLE public.expertise_tag_dismissal (
    organization_id character varying(255) NOT NULL,
    tag_low character varying(80) NOT NULL,
    tag_high character varying(80) NOT NULL
);

ALTER TABLE ONLY public.expertise_tag_dismissal
    ADD CONSTRAINT expertise_tag_dismissal_pkey PRIMARY KEY (organization_id, tag_low, tag_high);

ALTER TABLE public.expertise_tag_dismissal ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.expertise_tag_dismissal
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

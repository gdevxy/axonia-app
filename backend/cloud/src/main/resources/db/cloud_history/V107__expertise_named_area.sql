-- A grouping a leader owns, as against the neighbourhood the map derives, which is recomputed on every render and
-- has nothing stable to attach a name to (roadmap 0066 declined naming that; this is a different object).
--
-- No FK on community_id, deliberately: expertise_signal.community_id has none either, and the expertise module
-- projects communities it does not own. The schema keeps that boundary the way the code does.
--
-- No per-table GRANT: the baseline's ALTER DEFAULT PRIVILEGES already covers axonia_app for tables and sequences
-- created by the migration role.

CREATE TABLE public.expertise_named_area (
    id bigserial PRIMARY KEY,
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    name character varying(80) NOT NULL
);

CREATE TABLE public.expertise_named_area_tag (
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    named_area_id bigint NOT NULL REFERENCES public.expertise_named_area (id) ON DELETE CASCADE,
    canonical_tag character varying(80) NOT NULL
);

-- One named area per tag, in the database rather than in a service: the map paints a tag one colour and stands it
-- on one piece of ground, so two named areas claiming it would force an arbitrary tiebreak between two things a
-- human deliberately said.
ALTER TABLE ONLY public.expertise_named_area_tag
    ADD CONSTRAINT expertise_named_area_tag_pkey PRIMARY KEY (organization_id, community_id, canonical_tag);

CREATE INDEX expertise_named_area_tag_by_area
    ON public.expertise_named_area_tag (named_area_id);

CREATE INDEX expertise_named_area_by_community
    ON public.expertise_named_area (organization_id, community_id);

ALTER TABLE public.expertise_named_area ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.expertise_named_area_tag ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.expertise_named_area
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

CREATE POLICY organization_isolation ON public.expertise_named_area_tag
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

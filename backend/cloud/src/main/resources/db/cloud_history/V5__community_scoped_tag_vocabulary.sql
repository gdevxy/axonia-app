-- The tag vocabulary belongs to the community that speaks it, not to the organization (backend ADR-0006).
-- Rebuild rather than ALTER: the backfill fans each org-wide row out into every community whose vocabulary
-- contains its tags, which is a row multiplication an ADD COLUMN cannot express.
--
-- No FK on community_id, deliberately: expertise_signal.community_id has none either. The expertise module
-- projects communities it does not own, and the schema keeps that boundary the way the code does.

CREATE TABLE public.expertise_tag_alias_v2 (
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    variant_tag character varying(80) NOT NULL,
    canonical_tag character varying(80) NOT NULL
);

-- An alias lands in every community that has ever signalled either side of it. A community that has signalled
-- only the canonical inherits a harmless no-op alias; a community that has signalled neither is not this
-- alias's business and does not get it.
INSERT INTO public.expertise_tag_alias_v2 (organization_id, community_id, variant_tag, canonical_tag)
SELECT DISTINCT a.organization_id, s.community_id, a.variant_tag, a.canonical_tag
  FROM public.expertise_tag_alias a
  JOIN public.expertise_signal s
    ON s.organization_id = a.organization_id
   AND s.tag IN (a.variant_tag, a.canonical_tag);

DROP TABLE public.expertise_tag_alias;
ALTER TABLE public.expertise_tag_alias_v2 RENAME TO expertise_tag_alias;

ALTER TABLE ONLY public.expertise_tag_alias
    ADD CONSTRAINT expertise_tag_alias_pkey PRIMARY KEY (organization_id, community_id, variant_tag);

ALTER TABLE public.expertise_tag_alias ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.expertise_tag_alias
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

CREATE TABLE public.expertise_tag_dismissal_v2 (
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    tag_low character varying(80) NOT NULL,
    tag_high character varying(80) NOT NULL
);

INSERT INTO public.expertise_tag_dismissal_v2 (organization_id, community_id, tag_low, tag_high)
SELECT DISTINCT d.organization_id, s.community_id, d.tag_low, d.tag_high
  FROM public.expertise_tag_dismissal d
  JOIN public.expertise_signal s
    ON s.organization_id = d.organization_id
   AND s.tag IN (d.tag_low, d.tag_high);

DROP TABLE public.expertise_tag_dismissal;
ALTER TABLE public.expertise_tag_dismissal_v2 RENAME TO expertise_tag_dismissal;

ALTER TABLE ONLY public.expertise_tag_dismissal
    ADD CONSTRAINT expertise_tag_dismissal_pkey PRIMARY KEY (organization_id, community_id, tag_low, tag_high);

ALTER TABLE public.expertise_tag_dismissal ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.expertise_tag_dismissal
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

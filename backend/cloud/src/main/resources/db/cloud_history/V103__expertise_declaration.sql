-- A member's own statement, in one community, that they are open to questions on a tag.
--
-- Not evidence and not a signal. It sits beside expertise_signal rather than in it, so the topic map,
-- the coverage readings and speaker suggestions, which read expertise_signal alone, cannot see one by
-- construction rather than by a filter somebody has to remember.
--
-- community_id is part of the key because the tag vocabulary belongs to the community (backend ADR-0006):
-- a curator's rename or delete reaches the declarations of their own community and no other.
-- community_id is a plain column, as on expertise_signal, not a foreign key.
--
-- declared_at is written by the application. No default, so SQL never stamps it.
CREATE TABLE public.expertise_declaration (
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    user_id character varying(255) NOT NULL,
    tag character varying(80) NOT NULL,
    declared_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.expertise_declaration
    ADD CONSTRAINT expertise_declaration_pkey PRIMARY KEY (organization_id, community_id, user_id, tag);

-- A member's own declarations across communities (their profile, export and erasure), as idx_expertise_signal_user.
CREATE INDEX idx_expertise_declaration_user ON public.expertise_declaration USING btree (organization_id, user_id);

ALTER TABLE public.expertise_declaration ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.expertise_declaration
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

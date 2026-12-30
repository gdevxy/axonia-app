--- One row per member, per artifact, per UTC day: an occasion of use, not a click. The unique key is
--- the dedup rule itself, so eleven clicks in an afternoon cannot become eleven rows no matter what
--- the caller does. Writes are ON CONFLICT DO NOTHING against it.
---
--- The contributor is deliberately NOT denormalised here, unlike bookmark.source_author_user_id.
--- Bookmarks lives in another bounded context and cannot join to artifact; knowledge owns both
--- tables, so self-opens are excluded by a local join instead. That leaves exactly one personal
--- column on the row, and erasure is a plain DELETE with no anonymise pass.
---
--- No version and no updated_at: an opening is an immutable event, never edited.

CREATE TABLE public.artifact_opening (
    id bigint NOT NULL,
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    artifact_id bigint NOT NULL,
    member_user_id character varying(255) NOT NULL,
    opened_on date NOT NULL,
    created_at timestamp with time zone NOT NULL
);

CREATE SEQUENCE public.artifact_opening_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;

ALTER SEQUENCE public.artifact_opening_id_seq OWNED BY public.artifact_opening.id;

ALTER TABLE ONLY public.artifact_opening
    ALTER COLUMN id SET DEFAULT nextval('public.artifact_opening_id_seq'::regclass);

ALTER TABLE ONLY public.artifact_opening
    ADD CONSTRAINT artifact_opening_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.artifact_opening
    ADD CONSTRAINT uq_artifact_opening_day UNIQUE (organization_id, artifact_id, member_user_id, opened_on);

ALTER TABLE ONLY public.artifact_opening
    ADD CONSTRAINT fk_artifact_opening_artifact FOREIGN KEY (artifact_id)
        REFERENCES public.artifact(id) ON DELETE CASCADE;

CREATE INDEX idx_artifact_opening_window ON public.artifact_opening
    USING btree (organization_id, community_id, created_at);

ALTER TABLE public.artifact_opening ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.artifact_opening
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

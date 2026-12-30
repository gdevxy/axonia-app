-- A member's own statement, in one community, that they want to learn a tag.
--
-- Not evidence and not a request for a session: nothing in expertise or events reads this table.
-- community_id is part of the key because the vocabulary belongs to the community; a curator's rename or delete
-- reaches the intents of their own community and no other. A plain column, as on expertise_declaration.
-- declared_at is written by the application. No default, so SQL never stamps it.
CREATE TABLE public.learning_intent (
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    user_id character varying(255) NOT NULL,
    tag character varying(80) NOT NULL,
    declared_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.learning_intent
    ADD CONSTRAINT learning_intent_pkey PRIMARY KEY (organization_id, community_id, user_id, tag);

-- A member's own intents across communities (their export and erasure), as idx_expertise_declaration_user.
CREATE INDEX idx_learning_intent_user ON public.learning_intent USING btree (organization_id, user_id);

ALTER TABLE public.learning_intent ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.learning_intent
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

--- An action item is a piece of operational work a community tracks to done. It is NOT a topic:
--- it has no votes and never occupies a slot, so it carries none of the talk-shaped lifecycle.
---
---   origin_session_id      history - the session it was raised at. Nothing branches on it.
---   checkpoint_session_id  current state - the session it is answered at.
---                          NULL means "the next session, whenever it is", NOT "unbound".
---                          Resolved at the one write that stores status = 'HELD'.
---   outcome                OPEN | DONE | DROPPED. DROPPED closes without credit.
CREATE TABLE public.action_item (
    id bigint NOT NULL,
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    title character varying(255) NOT NULL,
    description text NOT NULL,
    raised_by_user_id character varying(255) NOT NULL,
    assignee_user_id character varying(255),
    due_date date,
    origin_session_id bigint,
    checkpoint_session_id bigint,
    outcome character varying(20) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint NOT NULL
);

CREATE SEQUENCE public.action_item_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;
ALTER SEQUENCE public.action_item_id_seq OWNED BY public.action_item.id;
ALTER TABLE ONLY public.action_item ALTER COLUMN id SET DEFAULT nextval('public.action_item_id_seq'::regclass);
ALTER TABLE ONLY public.action_item ADD CONSTRAINT action_item_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.action_item
    ADD CONSTRAINT action_item_community_id_fkey FOREIGN KEY (community_id) REFERENCES public.communities(id);
ALTER TABLE ONLY public.action_item
    ADD CONSTRAINT action_item_origin_session_id_fkey FOREIGN KEY (origin_session_id)
    REFERENCES public.community_session(id) ON DELETE SET NULL;
ALTER TABLE ONLY public.action_item
    ADD CONSTRAINT action_item_checkpoint_session_id_fkey FOREIGN KEY (checkpoint_session_id)
    REFERENCES public.community_session(id) ON DELETE SET NULL;

CREATE TABLE public.action_item_tag (
    action_item_id bigint NOT NULL,
    tag character varying(50) NOT NULL
);
ALTER TABLE ONLY public.action_item_tag
    ADD CONSTRAINT action_item_tag_pkey PRIMARY KEY (action_item_id, tag);
ALTER TABLE ONLY public.action_item_tag
    ADD CONSTRAINT action_item_tag_item_fkey FOREIGN KEY (action_item_id)
    REFERENCES public.action_item(id) ON DELETE CASCADE;

--- One row per session-decided answer. The parent's `outcome` is state; these rows are the log,
--- which is why both exist: an item closed by ticking its box has no session to attribute.
--- Carry count is count(*) WHERE outcome = 'CARRIED', never a counter column.
CREATE TABLE public.action_item_checkpoint (
    id bigint NOT NULL,
    organization_id character varying(255) NOT NULL,
    action_item_id bigint NOT NULL,
    session_id bigint NOT NULL,
    outcome character varying(20) NOT NULL,
    decided_by_user_id character varying(255) NOT NULL,
    decided_at timestamp with time zone NOT NULL
);

CREATE SEQUENCE public.action_item_checkpoint_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;
ALTER SEQUENCE public.action_item_checkpoint_id_seq OWNED BY public.action_item_checkpoint.id;
ALTER TABLE ONLY public.action_item_checkpoint
    ALTER COLUMN id SET DEFAULT nextval('public.action_item_checkpoint_id_seq'::regclass);
ALTER TABLE ONLY public.action_item_checkpoint
    ADD CONSTRAINT action_item_checkpoint_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.action_item_checkpoint
    ADD CONSTRAINT action_item_checkpoint_item_fkey FOREIGN KEY (action_item_id)
    REFERENCES public.action_item(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.action_item_checkpoint
    ADD CONSTRAINT action_item_checkpoint_session_fkey FOREIGN KEY (session_id)
    REFERENCES public.community_session(id) ON DELETE CASCADE;

CREATE INDEX idx_action_item_organization_community ON public.action_item USING btree (organization_id, community_id);
CREATE INDEX idx_action_item_checkpoint_session_id ON public.action_item USING btree (checkpoint_session_id);
CREATE INDEX idx_action_item_origin_session ON public.action_item USING btree (origin_session_id);
CREATE INDEX idx_action_item_community_fk ON public.action_item USING btree (community_id);
CREATE INDEX idx_action_item_checkpoint_item ON public.action_item_checkpoint USING btree (action_item_id);
CREATE INDEX idx_action_item_checkpoint_session_fk ON public.action_item_checkpoint USING btree (session_id);

ALTER TABLE public.action_item ENABLE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON public.action_item
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

ALTER TABLE public.action_item_checkpoint ENABLE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON public.action_item_checkpoint
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

--- action_item_tag gets no policy, matching topic_tag: it carries no organization_id and is
--- reached only through its parent.

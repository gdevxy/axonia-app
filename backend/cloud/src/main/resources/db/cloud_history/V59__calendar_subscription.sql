--- A calendar client cannot authenticate, so the URL is the credential. The token is 32 random bytes,
--- handed out once and never stored: only its SHA-256 lives here, following personal_access_token and
--- impersonation_session, so a dump of this table yields no working feed URL.
---
--- An opaque stored token rather than the stateless HMAC of UnsubscribeTokens, because reset has to
--- actually invalidate. A signed token cannot be revoked without a row, and last_fetched_at needs a
--- row regardless.
---
--- The auth_lookup policy mirrors community_invite_auth_lookup verbatim and for the same reason:
--- resolving a bearer to its row necessarily happens before any Organization is in scope, so an
--- org-scoped SELECT policy would make the credential unusable. Writes stay org-scoped.

CREATE TABLE public.calendar_subscription (
    id bigint NOT NULL,
    organization_id character varying(255) NOT NULL,
    community_id bigint NOT NULL,
    user_id character varying(255) NOT NULL,
    token_hash character varying(64) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    last_fetched_at timestamp with time zone,
    last_fetched_agent character varying(255),
    version bigint NOT NULL
);

CREATE SEQUENCE public.calendar_subscription_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;

ALTER SEQUENCE public.calendar_subscription_id_seq OWNED BY public.calendar_subscription.id;

ALTER TABLE ONLY public.calendar_subscription
    ALTER COLUMN id SET DEFAULT nextval('public.calendar_subscription_id_seq'::regclass);

ALTER TABLE ONLY public.calendar_subscription
    ADD CONSTRAINT calendar_subscription_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.calendar_subscription
    ADD CONSTRAINT uq_calendar_subscription_token UNIQUE (token_hash);

ALTER TABLE ONLY public.calendar_subscription
    ADD CONSTRAINT uq_calendar_subscription_member UNIQUE (organization_id, community_id, user_id);

CREATE INDEX idx_calendar_subscription_org ON public.calendar_subscription USING btree (organization_id);

ALTER TABLE public.calendar_subscription ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.calendar_subscription
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

CREATE POLICY calendar_subscription_auth_lookup ON public.calendar_subscription
    FOR SELECT USING (true);

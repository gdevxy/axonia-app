-- Operator impersonation sessions (design: docs/superpowers/specs/2026-07-26-operator-impersonation-design.md).
--
-- An impersonation session is an axonia-issued credential, not a Keycloak one: Keycloak's supported
-- token exchange does not implement subject impersonation. The row IS the session, so the 30-minute
-- box, live revocation and the "is this request impersonated" fact are all properties of one record
-- checked on every request.
--
-- The auth_lookup policy mirrors personal_access_token_auth_lookup verbatim and for the same reason:
-- resolving a bearer to its row necessarily happens before any Organization is in scope, so an
-- org-scoped SELECT policy would make the credential unusable. Writes stay org-scoped.
--
-- token_hash is nullable because the bearer is issued at redeem, not at mint. A hash cannot be
-- reversed, so a bearer minted alongside the handoff code could never be handed over afterwards.
-- Minting therefore stores only handoff_code_hash; redeeming generates the bearer, stores its hash
-- and stamps redeemed_at. A row whose token_hash is still null has never handed a credential out.
--
-- target_display_name and target_email are snapshotted so the redeem response can name the person.
-- Redeem runs unauthenticated and before any Organization is in scope, so it cannot read
-- identity_user, which is org-scoped by RLS.
--
-- target_groups is a snapshot taken at mint from Keycloak (realm group memberships plus the `groups`
-- user attribute). It is deliberately not re-read per request: the session cannot renew, so a
-- snapshot is honest, and it keeps authentication a single-row read with no outbound call.

CREATE TABLE public.impersonation_session (
    id bigint NOT NULL,
    organization_id character varying(255) NOT NULL,
    target_user_id character varying(255) NOT NULL,
    target_display_name character varying(255) NOT NULL,
    target_email character varying(320),
    token_hash character varying(64),
    handoff_code_hash character varying(64),
    operator_subject character varying(255) NOT NULL,
    operator_email character varying(320),
    target_groups character varying(2048) DEFAULT ''::character varying NOT NULL,
    handoff_expires_at timestamp with time zone NOT NULL,
    redeemed_at timestamp with time zone,
    started_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    ended_at timestamp with time zone,
    ended_reason character varying(32),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint NOT NULL
);

CREATE SEQUENCE public.impersonation_session_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;
ALTER SEQUENCE public.impersonation_session_id_seq OWNED BY public.impersonation_session.id;
ALTER TABLE ONLY public.impersonation_session
    ALTER COLUMN id SET DEFAULT nextval('public.impersonation_session_id_seq'::regclass);

ALTER TABLE ONLY public.impersonation_session
    ADD CONSTRAINT impersonation_session_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.impersonation_session
    ADD CONSTRAINT uq_impersonation_session_hash UNIQUE (token_hash);
ALTER TABLE ONLY public.impersonation_session
    ADD CONSTRAINT uq_impersonation_session_handoff UNIQUE (handoff_code_hash);

CREATE INDEX idx_impersonation_session_live
    ON public.impersonation_session USING btree (organization_id, ended_at, expires_at);

ALTER TABLE public.impersonation_session ENABLE ROW LEVEL SECURITY;

CREATE POLICY impersonation_session_auth_lookup ON public.impersonation_session
    FOR SELECT USING (true);

CREATE POLICY impersonation_session_org_write ON public.impersonation_session
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.impersonation_session TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.impersonation_session
    FOR SELECT TO axonia_backoffice_read USING (true);

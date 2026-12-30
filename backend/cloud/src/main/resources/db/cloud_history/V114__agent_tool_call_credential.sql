-- A tool call names exactly one credential: the personal access token or the OAuth connection that made it.
-- Every existing row names its token only, so the CHECK validates.
ALTER TABLE public.agent_tool_call ALTER COLUMN token_id DROP NOT NULL;

ALTER TABLE public.agent_tool_call ADD CONSTRAINT ck_agent_tool_call_one_credential
    CHECK (num_nonnulls(token_id, connection_id) = 1);

-- A token's organization is its connection's. The scope model trusts the token's organization_id, which is read
-- before any organization is known, so the schema ties the two together.
ALTER TABLE public.agent_connection ADD CONSTRAINT uq_agent_connection_id_org UNIQUE (id, organization_id);

ALTER TABLE public.agent_connection_token DROP CONSTRAINT fk_agent_connection_token_connection;

ALTER TABLE public.agent_connection_token ADD CONSTRAINT fk_agent_connection_token_connection
    FOREIGN KEY (connection_id, organization_id) REFERENCES public.agent_connection (id, organization_id)
    ON DELETE CASCADE;

-- A member's per-message-type notification preference (spec Decision 6). An absent row means enabled: the default
-- costs no writes, so a member who never visits the settings page has no rows at all.
CREATE TABLE public.communication_preference (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id character varying(255) NOT NULL,
    user_id         character varying(255) NOT NULL,
    message_type    character varying(32)  NOT NULL,
    enabled         boolean NOT NULL,
    created_at      timestamp with time zone NOT NULL,
    updated_at      timestamp with time zone NOT NULL,
    version         bigint NOT NULL,
    CONSTRAINT communication_preference_unique UNIQUE (organization_id, user_id, message_type)
);

ALTER TABLE public.communication_preference ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.communication_preference
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

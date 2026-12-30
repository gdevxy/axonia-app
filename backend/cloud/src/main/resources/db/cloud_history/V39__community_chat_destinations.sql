-- One webhook per community was a slot, not a model: a guild working across two Slack channels, or across Slack and
-- Teams, could not be served at all. The six chat_* columns V38 put on communities become rows.

CREATE TABLE public.community_chat_destination (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id      character varying(255) NOT NULL,
    community_id         bigint NOT NULL REFERENCES public.communities (id),
    name                 character varying(80)  NOT NULL,
    webhook_url          text NOT NULL,
    broken               boolean NOT NULL DEFAULT false,
    consecutive_failures integer NOT NULL DEFAULT 0,
    last_posted_at       timestamp with time zone,
    last_failure_at      timestamp with time zone,
    last_error           text,
    created_at           timestamp with time zone NOT NULL,
    updated_at           timestamp with time zone NOT NULL,
    version              bigint NOT NULL,
    CONSTRAINT community_chat_destination_named_once UNIQUE (community_id, name)
);

CREATE INDEX community_chat_destination_by_community
    ON public.community_chat_destination (organization_id, community_id);

-- Every configured channel becomes one destination, named after its own masked URL: the only name derivable from what
-- is stored, since neither Slack nor Teams reveals a channel name through a webhook URL. A leader renames it in one
-- click. The mask is host + '/...' + the last four characters, the same shape ChatWebhookUrls.mask produces.
INSERT INTO public.community_chat_destination
    (organization_id, community_id, name, webhook_url, broken, consecutive_failures,
     last_posted_at, last_failure_at, last_error, created_at, updated_at, version)
SELECT c.organization_id,
       c.id,
       coalesce(substring(c.chat_webhook_url from '^https?://([^/]+)'), 'chat')
           || '/...' || right(c.chat_webhook_url, 4),
       c.chat_webhook_url,
       c.chat_broken,
       c.chat_consecutive_failures,
       c.chat_last_posted_at,
       c.chat_last_failure_at,
       c.chat_last_error,
       c.updated_at,
       c.updated_at,
       0
  FROM public.communities c
 WHERE c.chat_webhook_url IS NOT NULL;

DO $$
DECLARE configured bigint; migrated bigint;
BEGIN
  SELECT count(*) INTO configured FROM public.communities WHERE chat_webhook_url IS NOT NULL;
  SELECT count(*) INTO migrated FROM public.community_chat_destination;
  IF configured <> migrated THEN
    RAISE EXCEPTION 'chat destination backfill copied % of % channels', migrated, configured;
  END IF;
END $$;

ALTER TABLE public.communities
    DROP COLUMN chat_webhook_url,
    DROP COLUMN chat_broken,
    DROP COLUMN chat_consecutive_failures,
    DROP COLUMN chat_last_posted_at,
    DROP COLUMN chat_last_failure_at,
    DROP COLUMN chat_last_error;

ALTER TABLE public.community_chat_destination ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.community_chat_destination
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- A chat delivery now names the destination it is for. NULL is the placeholder written at enqueue, which resolves the
-- community's destinations on its first claim and expands into one row per destination. No foreign key: a destination
-- removed between expansion and drain must read as NotConfigured and suppress, not force one context's cascade to
-- decide another context's rows.
ALTER TABLE public.communication_delivery
    ADD COLUMN chat_destination_id bigint;

DROP INDEX public.communication_delivery_chat_once;

CREATE UNIQUE INDEX communication_delivery_chat_placeholder_once
    ON public.communication_delivery (message_id)
 WHERE channel = 'CHAT' AND chat_destination_id IS NULL;

CREATE UNIQUE INDEX communication_delivery_chat_post_once
    ON public.communication_delivery (message_id, chat_destination_id)
 WHERE channel = 'CHAT' AND chat_destination_id IS NOT NULL;

-- The ubiquitous language moves from channel to destination, so the stored reasons move with it rather than sitting in
-- the record contradicting the code that writes them.
UPDATE public.communication_delivery SET suppressed_reason = 'NO_DESTINATION'    WHERE suppressed_reason = 'NO_CHANNEL';
UPDATE public.communication_delivery SET suppressed_reason = 'DESTINATION_BROKEN' WHERE suppressed_reason = 'CHANNEL_BROKEN';

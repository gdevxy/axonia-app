-- A chat post is one more delivery on the same message, not a second outbox: it inherits retry, backoff, bounded
-- attempts, stuck-row recovery and the one frozen facts blob, which is what makes a post and its email provably the
-- same account of the same thing rather than two renderings kept in step by hand.
ALTER TABLE public.communication_delivery
    ADD COLUMN channel character varying(8) NOT NULL DEFAULT 'EMAIL';

-- A chat row is addressed to a room, not a person.
ALTER TABLE public.communication_delivery
    ALTER COLUMN user_id DROP NOT NULL;

-- communication_delivery_once (message_id, user_id) still constrains every mail row exactly as before, and simply
-- stops applying to chat rows, because Postgres treats nulls as distinct. The chat guarantee therefore gets its own
-- index, which states the rule outright: one post per message, however often a producer re-runs.
CREATE UNIQUE INDEX communication_delivery_chat_once
    ON public.communication_delivery (message_id) WHERE channel = 'CHAT';

ALTER TABLE public.communication_delivery
    ADD CONSTRAINT communication_delivery_recipient_shape
    CHECK ((channel = 'EMAIL' AND user_id IS NOT NULL) OR (channel = 'CHAT' AND user_id IS NULL));

-- The channel's destination and its health live beside the community's other communication settings (V23). The URL
-- is a bearer token for a room: it is never returned to a client, and it is stored like every other tenant setting.
ALTER TABLE public.communities
    ADD COLUMN chat_webhook_url          text,
    ADD COLUMN chat_broken               boolean NOT NULL DEFAULT false,
    ADD COLUMN chat_consecutive_failures integer NOT NULL DEFAULT 0,
    ADD COLUMN chat_last_posted_at       timestamp with time zone,
    ADD COLUMN chat_last_failure_at      timestamp with time zone,
    ADD COLUMN chat_last_error           text;

-- An in-app entry is one more delivery on the same message, so a member who gets both the mail and the entry has two
-- rows sharing (message_id, user_id). The per-recipient key must therefore carry the channel. Nulls stay distinct, so
-- the chat guarantees V38 built on this constraint's absence for chat rows are unaffected.
ALTER TABLE public.communication_delivery
    ADD COLUMN read_at timestamp with time zone;

ALTER TABLE public.communication_delivery
    DROP CONSTRAINT communication_delivery_once;

ALTER TABLE public.communication_delivery
    ADD CONSTRAINT communication_delivery_once UNIQUE (message_id, user_id, channel);

ALTER TABLE public.communication_delivery
    DROP CONSTRAINT communication_delivery_recipient_shape;

ALTER TABLE public.communication_delivery
    ADD CONSTRAINT communication_delivery_recipient_shape
    CHECK ((channel = 'EMAIL'  AND user_id IS NOT NULL)
        OR (channel = 'CHAT'   AND user_id IS NULL)
        OR (channel = 'IN_APP' AND user_id IS NOT NULL AND chat_destination_id IS NULL));

-- The panel's own read: one member's sent entries, newest first, paged by the (sent_at, id) cursor.
CREATE INDEX communication_delivery_panel
    ON public.communication_delivery (organization_id, user_id, sent_at DESC, id DESC)
 WHERE channel = 'IN_APP' AND status = 'SENT';

-- The badge's read, which asks only how many are unread and never reads a row.
CREATE INDEX communication_delivery_unread
    ON public.communication_delivery (organization_id, user_id)
 WHERE channel = 'IN_APP' AND status = 'SENT' AND read_at IS NULL;

CREATE INDEX communication_message_by_age
    ON public.communication_message (created_at);

-- What survives a message's expiry. It carries no facts, no template and no user_id: nothing here identifies anybody,
-- which is why it is safe to keep forever. Its unique key is deliberately the same one communication_message carries,
-- because enqueue consults one and then the other, and one-delivery-per-recipient depends on that pair covering the
-- whole life of a subject rather than only the ninety days its rows survive.
CREATE TABLE public.communication_expired_message (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id   character varying(255) NOT NULL,
    message_type      character varying(32)  NOT NULL,
    subject_ref       character varying(255) NOT NULL,
    pending_count     integer NOT NULL,
    sent_count        integer NOT NULL,
    suppressed_count  integer NOT NULL,
    unreachable_count integer NOT NULL,
    abandoned_count   integer NOT NULL,
    expired_at        timestamp with time zone NOT NULL,
    CONSTRAINT communication_expired_message_once UNIQUE (organization_id, message_type, subject_ref)
);

ALTER TABLE public.communication_expired_message ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.communication_expired_message
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

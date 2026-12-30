--- What a person paid, and the card they paid it with. Subject-scoped for READS as well as writes, unlike
--- standing itself: whether somebody holds a standing is public because a ring renders beside their name,
--- but what they were charged is theirs alone.
---
--- The idempotency key is axonia's own and is derived from the subject and the term start rather than
--- randomly, so it survives a process restart. The provider offers none, and this key is the only thing
--- standing between a tick that crashed mid-call and a second collection.
---
--- No cardholder name and no card number, exactly as billing_payment_method holds none. That is what lets
--- erasure ANONYMISE the charge's subject and keep the money, rather than having to choose between losing
--- the revenue record and retaining a named financial record axonia is not the legal keeper of.

CREATE TABLE public.standing_charge (
    id bigint NOT NULL,
    subject character varying(255) NOT NULL,
    amount_minor bigint NOT NULL,
    currency character varying(3) NOT NULL,
    state character varying(16) NOT NULL,
    idempotency_key character varying(255) NOT NULL,
    provider_transaction_id character varying(255),
    failure_reason character varying(255),
    term_start date NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE SEQUENCE public.standing_charge_id_seq
    START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE CACHE 1;

ALTER SEQUENCE public.standing_charge_id_seq OWNED BY public.standing_charge.id;

ALTER TABLE ONLY public.standing_charge
    ALTER COLUMN id SET DEFAULT nextval('public.standing_charge_id_seq'::regclass);

ALTER TABLE ONLY public.standing_charge
    ADD CONSTRAINT standing_charge_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.standing_charge
    ADD CONSTRAINT uq_standing_charge_idempotency UNIQUE (idempotency_key);

CREATE INDEX idx_standing_charge_open ON public.standing_charge USING btree (state, created_at);

ALTER TABLE public.standing_charge ENABLE ROW LEVEL SECURITY;

CREATE POLICY standing_charge_subject_isolation ON public.standing_charge
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

CREATE TABLE public.standing_card (
    subject character varying(255) NOT NULL,
    brand character varying(64) NOT NULL,
    last_four character varying(4) NOT NULL,
    expiry_month integer NOT NULL,
    expiry_year integer NOT NULL,
    provider_customer_id character varying(255) NOT NULL,
    provider_subscription_id character varying(255),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.standing_card
    ADD CONSTRAINT standing_card_pkey PRIMARY KEY (subject);

ALTER TABLE public.standing_card ENABLE ROW LEVEL SECURITY;

CREATE POLICY standing_card_subject_isolation ON public.standing_card
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

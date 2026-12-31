-- What is still to be brought in line at the identity provider: an email domain with its claim and route, or a provider
-- that a write to a connection creates and that stays only if the write is committed.
CREATE TABLE public.email_domain_settlement (
    id              uuid                     DEFAULT gen_random_uuid() NOT NULL,
    organization_id character varying(255)   NOT NULL,
    domain          character varying(253),
    provider_alias  character varying(255),
    due_at          timestamp with time zone NOT NULL,
    CONSTRAINT email_domain_settlement_pkey PRIMARY KEY (id),
    CONSTRAINT email_domain_settlement_one_subject CHECK (num_nonnulls(domain, provider_alias) = 1)
);

CREATE INDEX email_domain_settlement_organization_idx ON public.email_domain_settlement (organization_id);

ALTER TABLE public.email_domain_settlement ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.email_domain_settlement
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- Every domain claimed by now is settled once.
INSERT INTO public.email_domain_settlement (organization_id, domain, due_at)
SELECT organization_id, domain, now() FROM public.sso_email_domain_claim;

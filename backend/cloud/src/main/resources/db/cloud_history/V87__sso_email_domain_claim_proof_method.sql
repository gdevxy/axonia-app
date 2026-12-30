-- How a domain's ownership was proved, and by which connection when Microsoft vouched for it (login methods
-- revamp, slice 1).
--
-- A DNS proof stands on its own: the record is in the domain's zone and nothing else has to remain true. A
-- Microsoft proof does not. It stands on a connection whose directory was proved by a real sign-in, and
-- EntraTenantProof.provedAtAfter clears that stamp the moment the connection is repointed at another
-- directory. Without vouched_by_connection_id there is no way to find the proofs that must fall with it, and
-- repointing a connection would launder one tenant's ownership into another's.
--
-- Nullable, because an unproved claim has no method. The backfill marks every already-proved row DNS_TXT,
-- which is the only way any of them can have been proved before this migration.

ALTER TABLE public.sso_email_domain_claim
    ADD COLUMN proof_method character varying(32),
    ADD COLUMN vouched_by_connection_id bigint;

UPDATE public.sso_email_domain_claim SET proof_method = 'DNS_TXT' WHERE verified_at IS NOT NULL;

-- Finding every proof one connection vouched for is the revocation path, run on every repoint.
CREATE INDEX idx_sso_email_domain_claim_vouched_by
    ON public.sso_email_domain_claim (vouched_by_connection_id)
    WHERE vouched_by_connection_id IS NOT NULL;

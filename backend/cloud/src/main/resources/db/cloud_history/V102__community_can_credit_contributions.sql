ALTER TABLE public.communities
    ADD COLUMN can_credit_contributions boolean NOT NULL DEFAULT false;

ALTER TABLE public.organization
    ADD COLUMN lifecycle_state character varying(16) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN closed_at timestamp with time zone,
    ADD COLUMN closed_by character varying(255);

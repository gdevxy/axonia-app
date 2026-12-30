ALTER TABLE public.community_session
    ADD COLUMN closed_at           timestamptz,
    ADD COLUMN wrap_up_release_at  timestamptz;

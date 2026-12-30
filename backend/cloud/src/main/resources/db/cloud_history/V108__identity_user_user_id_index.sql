-- The Members window collapses per-organization identity rows by user_id for every hub member on every list read.
CREATE INDEX idx_identity_user_user_id ON public.identity_user (user_id);

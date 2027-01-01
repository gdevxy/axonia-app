-- Stored images whose last row is gone. Each is written with the change that drops it and stays until the store no
-- longer holds it. It has no foreign key, because it outlives the Organization it names.
CREATE TABLE public.stored_media_removal (
    media_key       character varying(512)   NOT NULL,
    organization_id character varying(255)   NOT NULL,
    requested_at    timestamp with time zone NOT NULL,
    CONSTRAINT stored_media_removal_pkey PRIMARY KEY (media_key)
);

ALTER TABLE public.stored_media_removal ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.stored_media_removal
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT (media_key, organization_id, requested_at) ON public.stored_media_removal TO axonia_communication_read;

CREATE POLICY communication_read ON public.stored_media_removal
    FOR SELECT TO axonia_communication_read USING (true);

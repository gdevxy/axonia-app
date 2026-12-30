-- One row per organization that has ever touched the setting. An absent row reads as off, which is the default a new
-- enterprise organization gets: the roundup reaches every present member of a provisioned directory, including people
-- who joined no community and asked axonia for nothing, so it never starts on its own.
CREATE TABLE public.roundup_settings (
    organization_id character varying(255) PRIMARY KEY,
    enabled         boolean NOT NULL DEFAULT false,
    created_at      timestamp with time zone NOT NULL,
    updated_at      timestamp with time zone NOT NULL,
    version         bigint NOT NULL
);

ALTER TABLE public.roundup_settings ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.roundup_settings
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

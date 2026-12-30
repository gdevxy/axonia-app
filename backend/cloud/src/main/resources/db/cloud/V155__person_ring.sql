-- The ring a person wears around their avatar, chosen freely and kept until they take it off.
-- Rooted at the person: isolated by app.current_subject, with no organization_id.
-- Everybody may read it, because it renders beside a name wherever that name appears.
CREATE TABLE public.person_ring (
    subject    character varying(255)   NOT NULL,
    ring       character varying(64)    NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT person_ring_pkey PRIMARY KEY (subject)
);

ALTER TABLE public.person_ring ENABLE ROW LEVEL SECURITY;

CREATE POLICY person_ring_public_read ON public.person_ring FOR SELECT USING (true);

CREATE POLICY person_ring_subject_write ON public.person_ring
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

-- A ring chosen before is worn again, also one whose paid term ended long ago.
INSERT INTO public.person_ring (subject, ring, created_at, updated_at)
SELECT subject, ring, created_at, updated_at
FROM public.standing;

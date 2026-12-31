-- A third way out of an Organization: its directory switched the person off, until it switches them on again.
ALTER TABLE public.organization_departure DROP CONSTRAINT organization_departure_reason_check;
ALTER TABLE public.organization_departure ADD CONSTRAINT organization_departure_reason_check
    CHECK (reason IN ('REMOVED', 'LEFT', 'DIRECTORY'));

-- What the directory last said about somebody an Owner removed, so that an Owner alone never undoes both.
ALTER TABLE public.organization_departure ADD COLUMN directory_off boolean DEFAULT false NOT NULL;

-- Who is back in an Organization and still has to be added to it at the identity provider.
CREATE TABLE public.organization_return (
    organization_id character varying(255)   NOT NULL,
    subject         character varying(255)   NOT NULL,
    returned_at     timestamp with time zone NOT NULL,
    CONSTRAINT organization_return_pkey PRIMARY KEY (organization_id, subject),
    CONSTRAINT organization_return_organization_fk FOREIGN KEY (organization_id)
        REFERENCES public.organization (id) ON DELETE CASCADE
);

ALTER TABLE public.organization_return ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.organization_return
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- Whoever a directory had switched off by now. A departure recorded already keeps its own reason.
INSERT INTO public.organization_departure (organization_id, subject, reason, departed_at)
SELECT person.organization_id, person.user_id, 'DIRECTORY', person.updated_at
  FROM public.identity_user person
  JOIN public.organization organization ON organization.id = person.organization_id
 WHERE NOT person.active
   AND person.user_id IS NOT NULL
   AND (person.external_id IS NOT NULL
        OR EXISTS (SELECT 1 FROM public.directory_group_member member
                    WHERE member.organization_id = person.organization_id
                      AND member.user_scim_id = person.scim_id))
ON CONFLICT (organization_id, subject) DO NOTHING;

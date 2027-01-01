-- How a company came into being and whether a link lets people in. One without a row was provisioned by the operator,
-- and its links are off until an Owner switches them on.
CREATE TABLE public.company_space (
    organization_id  character varying(255)   NOT NULL,
    opened_by_person boolean                  NOT NULL,
    invite_links     boolean                  NOT NULL,
    created_at       timestamp with time zone NOT NULL,
    updated_at       timestamp with time zone NOT NULL,
    CONSTRAINT company_space_pkey PRIMARY KEY (organization_id),
    CONSTRAINT company_space_organization_fk FOREIGN KEY (organization_id)
        REFERENCES public.organization (id) ON DELETE CASCADE
);

ALTER TABLE public.company_space ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.company_space
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- The identity provider's Organizations that have to go: one whose own Organization was deleted, or one created for an
-- opening that has not been committed. It has no foreign key, because it outlives the Organization it names.
CREATE TABLE public.identity_organization_removal (
    organization_id character varying(255)   NOT NULL,
    due_at          timestamp with time zone NOT NULL,
    begun_at        timestamp with time zone,
    CONSTRAINT identity_organization_removal_pkey PRIMARY KEY (organization_id)
);

ALTER TABLE public.identity_organization_removal ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.identity_organization_removal
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT (organization_id, due_at) ON public.identity_organization_removal TO axonia_communication_read;

CREATE POLICY communication_read ON public.identity_organization_removal
    FOR SELECT TO axonia_communication_read USING (true);

-- Who owns which communities and companies, for the limit on how many one person may own. The question crosses
-- Organizations, so a view answers it to the discovery role alone, and nothing else of a role binding is readable.
CREATE VIEW public.owned_space AS
SELECT binding.subject_id AS subject, binding.organization_id
  FROM public.role_binding binding
  JOIN public.role role ON role.id = binding.role_id
 WHERE binding.subject_type = 'USER'
   AND role.system
   AND role.slug = 'owner';

REVOKE ALL ON public.owned_space FROM axonia_app;
GRANT SELECT ON public.owned_space TO axonia_communication_read;

-- Owners founded before invite:write existed hold every permission of their founding only; a hub never holds it.
INSERT INTO public.role_permission (role_id, permission)
SELECT r.id, 'invite:write'
FROM public.role r
JOIN public.organization o ON o.id = r.organization_id
WHERE r.system = true
  AND r.slug = 'owner'
  AND o.kind <> 'HUB'
  AND NOT EXISTS (
      SELECT 1 FROM public.role_permission rp
      WHERE rp.role_id = r.id AND rp.permission = 'invite:write'
  );

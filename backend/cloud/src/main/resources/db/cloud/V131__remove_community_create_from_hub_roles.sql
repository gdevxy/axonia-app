-- community:create no longer applies in a hub: its one community is born with it and another is refused.
-- Strips it from every hub role, system or custom, so no hub role holds a permission the hub refuses to accept.
DELETE FROM public.role_permission rp
USING public.role r
JOIN public.organization o ON o.id = r.organization_id
WHERE rp.role_id = r.id
  AND o.kind = 'HUB'
  AND rp.permission = 'community:create';

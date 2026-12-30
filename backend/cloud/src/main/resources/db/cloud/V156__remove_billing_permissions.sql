-- The two billing permissions name nothing any more, so no role holds them: neither a system role nor a company's own.
DELETE FROM public.role_permission
WHERE permission IN ('billing:read', 'billing:pay');

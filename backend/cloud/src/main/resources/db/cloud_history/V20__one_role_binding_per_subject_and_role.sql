-- One binding per (organization, subject, role): a role is either held or it is not.
--
-- role_binding carried no uniqueness at all, so granting a role somebody already held inserted a
-- second, indistinguishable row instead of being refused. Two rows for one grant is not a cosmetic
-- duplicate: per ADR-0008 a binding IS the grant, so the authority only really goes away once EVERY
-- row is revoked. An administrator who revokes "the" role watches the chip stay on the user and has
-- no way to tell from the UI that a twin row is still granting it. It also duplicated the person's
-- effective roles, which is where the React duplicate-key warning on the Users roster came from.
--
-- Found by granting the same role twice through the real admin UI while chasing the stale detail
-- drawer: nothing in the API, the service, or the schema pushed back.
--
-- The dedupe has to run before the constraint or the constraint cannot be added at all. Lowest id
-- survives: that is the original grant, the one whose created_at the roster has been showing.
-- RoleBindingService.guardNotAlreadyBound now refuses the same thing one layer up, with a message
-- naming the role; this constraint is the backstop for every other writer (seeding, SCIM
-- reconciliation, a future import) that never passes through that service.
DELETE FROM public.role_binding a
 USING public.role_binding b
 WHERE a.organization_id = b.organization_id
   AND a.subject_type = b.subject_type
   AND a.subject_id = b.subject_id
   AND a.role_id = b.role_id
   AND a.id > b.id;

ALTER TABLE public.role_binding
    ADD CONSTRAINT role_binding_subject_role_unique
    UNIQUE (organization_id, subject_type, subject_id, role_id);

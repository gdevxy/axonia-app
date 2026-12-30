-- The back-office window on the person axis (roadmap 0068, Plan A).
--
-- axonia_backoffice_read is the operator surface's single privileged read path, created in V14 and
-- widened per table ever since (V17, V18, V21, V46, V53). This is its first reach onto the subject
-- axis: an Axonian may belong to no Organization at all, so the roster's organization-shaped reads
-- cannot find one.
--
-- Table-level GRANT and a permissive backoffice_read policy, matching V46 and V53 rather than V48
-- and V65's column-level grants. Those two are the tenant-discovery role, whose whole point is that
-- a tick may see a term is open and may not see what anybody was charged. This role is the opposite:
-- the operator surface exists to read exactly what somebody was charged and why it failed, so a
-- column grant here would only be a list to forget to extend.
--
-- standing already carries standing_public_read (FOR SELECT USING (true), no TO clause), which
-- applies to this role too. A policy is not a privilege, so the GRANT is still required and no
-- second policy is.

GRANT SELECT ON public.standing TO axonia_backoffice_read;

GRANT SELECT ON public.standing_charge TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.standing_charge
    FOR SELECT TO axonia_backoffice_read USING (true);

GRANT SELECT ON public.standing_card TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.standing_card
    FOR SELECT TO axonia_backoffice_read USING (true);

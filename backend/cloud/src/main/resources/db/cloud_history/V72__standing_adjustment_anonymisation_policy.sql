-- Erasure's ANONYMISE disposition on standing_adjustment (roadmap 0068, Plan A, ADR-0017).
--
-- The same shape as V66 on standing_charge, one table over. V71 scopes standing_adjustment on
-- app.current_subject for reads as well as writes, so the eraser's UPDATE hits the exact wall V66
-- describes: standing_adjustment_subject_isolation's WITH CHECK requires the row that comes out to
-- still name the person in force, which an erasure surrogate never does, and even a permissive
-- FOR UPDATE policy of its own would still leave the anonymised row invisible under every SELECT
-- policy, which aborts the write regardless.
--
-- The fix is the same third GUC V66 already declares, app.erasure_surrogate, reused rather than
-- duplicated: StandingPersonDataEraser sets it once per transaction and both UPDATEs - this table's
-- and standing_charge's - run under that one declaration.

CREATE POLICY standing_adjustment_anonymised_read ON public.standing_adjustment
    FOR SELECT
    USING (((subject)::text = current_setting('app.erasure_surrogate'::text, true))
        AND starts_with((subject)::text, 'erased:'));

CREATE POLICY standing_adjustment_anonymise ON public.standing_adjustment
    FOR UPDATE
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.erasure_surrogate'::text, true))
        AND starts_with((subject)::text, 'erased:'));

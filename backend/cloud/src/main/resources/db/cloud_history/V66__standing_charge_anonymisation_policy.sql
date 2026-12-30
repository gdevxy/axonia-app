-- Erasure's ANONYMISE disposition on standing_charge (roadmap 0061, ADR-0017).
--
-- V64 scopes this table on app.current_subject for reads as well as writes, and that makes the one
-- write an erasure has to perform impossible for axonia_app as the table stands. Two separate rules
-- block it, and only the first is obvious:
--
--   1. standing_charge_subject_isolation is FOR ALL, so its WITH CHECK governs the UPDATE: the row
--      that comes out must still name the person in force, and an erasure surrogate never can.
--   2. Postgres additionally requires an updated row to remain visible under the table's SELECT
--      policies. So even a permissive FOR UPDATE policy of its own is not enough - the anonymised row
--      has to be readable by somebody, or the UPDATE aborts with "new row violates row-level security
--      policy" regardless.
--
-- Neither is visible to any existing test: jdbc:tc connects as the table owner and bypasses RLS by
-- ownership, so the eraser passes green there and takes down a person's account erasure in production
-- instead. StandingRlsStackIsolationTest connects as axonia_app to prove otherwise.
--
-- The narrowest fix that satisfies both rules without opening a read hole: a third GUC, set by the
-- eraser for the length of its own transaction, naming the exact surrogate it is about to write.
--   - The UPDATE may only start from a row the person in force already owns (USING, as V64).
--   - It may only produce the one value the caller declared up front, and that value must itself be
--     an erasure surrogate (WITH CHECK). The declaration alone would already be narrow, but the
--     'erased:' constraint costs nothing and stops the mechanism from being usable to write any
--     other subject onto a charge - it can only ever be used to forget, never to reattribute.
--   - The anonymised row is readable only while that same declaration is in force, which is inside
--     the erasing transaction and nowhere else. With no surrogate declared, current_setting returns
--     NULL and both policies are simply false, so nothing about anybody's charges becomes readable.
--
-- 'erased:' is the prefix SurrogateIds mints and is not a subject anybody can ever sign in as.
--
-- The obvious alternative - letting any connection read every row whose subject LIKE 'erased:%' -
-- would work too and is rejected: those rows name nobody, but they are still axonia's commercial
-- record, and the promise this table makes is that what a person paid is theirs alone.

CREATE POLICY standing_charge_anonymised_read ON public.standing_charge
    FOR SELECT
    USING (((subject)::text = current_setting('app.erasure_surrogate'::text, true))
        AND starts_with((subject)::text, 'erased:'));

CREATE POLICY standing_charge_anonymise ON public.standing_charge
    FOR UPDATE
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.erasure_surrogate'::text, true))
        AND starts_with((subject)::text, 'erased:'));

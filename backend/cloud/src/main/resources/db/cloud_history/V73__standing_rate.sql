-- What one person pays, when it is not what everybody pays (roadmap 0068, Plan B).
--
-- NOT a column on standing, and that is the load-bearing decision. V63 gave standing a permissive
-- read policy - standing_public_read, FOR SELECT USING (true) - and justified it in its own comment:
-- safe only because that row holds nothing but a subject, a ring name and two dates, while what a
-- person PAID lives in standing_charge, which is subject-scoped for reads as well as writes. A price
-- column on standing would make what each person pays readable by anybody who can see their avatar,
-- on the very surface that resolves forty rings for an attendee list. Row-level security is
-- row-level, so no policy could hide one column of a row it must otherwise expose.
--
-- Absence of a row means the configured list price. The overwhelming majority of holders will never
-- have one, so this table stays small and the common path is a miss.
--
-- amount_minor's floor of one minor unit is not tidiness. billing already refuses to raise a zero
-- charge (PeriodCloseUnit.close returns early when the period accrued nothing), and pushing a zero
-- through this module's charge path would be worse than pointless: IncomingCard records that a
-- zero-value transaction reports authorized and never captures, which is not completed, and this
-- module never records an unknown outcome as a failure. The charge would sit PENDING for good, the
-- paid-through date would never advance, and the daily sweep would ask the provider about it every
-- morning for the life of the row. A free standing is a COMP, which raises no charge at all.
--
-- No foreign key on discount_event_id yet: the table it would reference is Task 3's, and a foreign
-- key to a table that does not exist would fail this migration outright. Task 3 adds the constraint
-- once its table exists, rather than this one guessing the target's name and shape.

CREATE TABLE public.standing_rate (
    subject           character varying(255) PRIMARY KEY,
    amount_minor      bigint,
    currency          character varying(3)   NOT NULL,
    origin            character varying(16)  NOT NULL,
    discount_event_id bigint,
    note              character varying(255),
    created_at        timestamp with time zone NOT NULL,
    updated_at        timestamp with time zone NOT NULL,
    CONSTRAINT standing_rate_origin_known CHECK (origin IN ('EVENT', 'OVERRIDE', 'COMP')),
    CONSTRAINT standing_rate_comp_has_no_amount CHECK ((amount_minor IS NULL) = (origin = 'COMP')),
    CONSTRAINT standing_rate_amount_above_zero CHECK (amount_minor IS NULL OR amount_minor >= 1),
    CONSTRAINT standing_rate_event_only_on_event CHECK ((discount_event_id IS NOT NULL) = (origin = 'EVENT'))
);

ALTER TABLE public.standing_rate ENABLE ROW LEVEL SECURITY;

-- Subject-scoped for reads as well as writes, like standing_charge and unlike standing itself: what
-- a person pays is theirs alone to read.
CREATE POLICY standing_rate_subject_isolation ON public.standing_rate
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

GRANT SELECT ON public.standing_rate TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.standing_rate
    FOR SELECT TO axonia_backoffice_read USING (true);

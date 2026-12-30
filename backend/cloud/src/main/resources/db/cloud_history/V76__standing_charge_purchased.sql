-- StandingCapture#raise and StandingCapture#extendTerm each independently compute "purchased" - a
-- repurchase after a lapse, as opposed to an ordinary renewal - from the same stored facts, at two
-- different reads separated in time by however long the provider takes to settle. raise's own
-- javadoc already named the risk: an operator write to standing (extendPaidThrough, end, comp)
-- landing in that window can move the facts extendTerm reads, so the two computations can disagree
-- about the very same charge.
--
-- purchased is the fix: the decision raise made, at the moment it priced the charge, is stored on
-- the charge itself and read back unchanged at settlement, rather than recomputed against state
-- that may have moved. DEFAULT false rather than true for the handful of charges already PENDING
-- when this migration runs: an ordinary renewal is the overwhelming majority of open charges, and a
-- false default only ever costs a rare in-flight repurchase its lock, recoverable by an operator
-- override; a true default could instead write a permanent EVENT rate lock nobody actually earned.

ALTER TABLE public.standing_charge
    ADD COLUMN purchased boolean NOT NULL DEFAULT false;

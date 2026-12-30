-- Layer two of the delivery gate used to mean "the community switched this message type off", which is why the
-- recorded reason named a community. It now also covers an organization switching its own roundup off, so the stored
-- value is renamed to say what the check actually asks: the subject this message is about has this type disabled.
-- Suppression reasons are an operator-facing record of why somebody did not get a message, so the historical rows are
-- migrated rather than left carrying a value the code no longer produces.
UPDATE public.communication_delivery
   SET suppressed_reason = 'SUBJECT_OFF'
 WHERE suppressed_reason = 'COMMUNITY_OFF';

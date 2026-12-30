-- JdbcOutbox.claim widened from PENDING-only to also retry a FAILED row under its attempt limit and reclaim a
-- SENDING row past its claim lease - a row a killed sweep (routinely a Railway redeploy's SIGTERM, not a rare
-- crash) left claimed and never marked. See JdbcOutbox.claim's javadoc for the full three-branch predicate and the
-- accepted-duplicate tradeoff the reclaim carries.
--
-- communication_outbox_pending covered status = 'PENDING' alone and cannot serve the widened predicate, so it is
-- replaced rather than kept alongside a second index: claim's inner SELECT scans exactly one index, an ordered id
-- scan pre-filtered to the three claimable statuses, so "ORDER BY id ... LIMIT :batch" can stop at the first
-- batchSize matches instead of scanning and sorting every row regardless of status. The three literal status values
-- are required for the planner to prove this partial index matches the query at plan time, the same requirement
-- JdbcOutbox.claim's javadoc explains for the single-status predicate this replaces - a bound parameter would defeat
-- that the moment pgjdbc switches to a server-side prepared statement.
--
-- The index cannot also prove the FAILED branch's attempts/updated_at condition or the SENDING branch's claimed_at
-- condition at plan time: those are bound parameters, evaluated as a filter during the scan rather than excluded by
-- the index itself. A FAILED row still inside its backoff window or a SENDING row still inside its lease is
-- therefore scanned, not skipped - a real cost under a large backlog of either.
DROP INDEX public.communication_outbox_pending;

CREATE INDEX communication_outbox_claimable
    ON public.communication_outbox (id)
 WHERE status IN ('PENDING', 'FAILED', 'SENDING');

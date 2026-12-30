# ADR-0009: Cluster-wide scheduled work runs on clustered Quartz

- **Status:** Accepted
- **Date:** 2026-10-07
- **Scope:** Backend
- **References:** [[docs/adr/0027-background-work-runs-per-organization.md]] · [[docs/adr/0020-rate-limit-state-is-shared-across-instances.md]] · [[docs/adr/0002-hexagonal-architecture-with-ddd.md]]

## Decision

**Scheduled work is split by what it is about: the cluster, or the instance.**
Work that must happen once across all running instances runs on Quartz with a clustered JDBC job store in Postgres.
Work that each instance does for itself stays on Spring's `@Scheduled`.

| Job | Runs on | Why |
| --- | --- | --- |
| `StandingRenewalTick` (Cloud) | Quartz | Charges a card; two instances presenting one charge is a double charge |
| `BillingSweep`, `BillingCollectionSweep` (Cloud) | Quartz | Close periods and collect money |
| `SsoWatchSweep`, `SuccessionRetentionSweep` (Cloud) | Quartz | Once per day is the contract; twice is waste |
| `CommunicationSweep` produce and retention, `AgentConnectionRetentionSweep` | Quartz | Idempotent, but heavy and meant once per interval |
| `CommunicationSweep` drain | `@Scheduled` | Every instance drains the outbox in parallel by design; `FOR UPDATE SKIP LOCKED` already shares the rows (ADR-0027) |
| `StoredMailServer.checkRevision` (Self-hosted) | `@Scheduled` | Refreshes this instance's own copy of the mail settings |

**Domain code never sees Quartz.**
A module contributes a job as a bean of the kernel type `dev.axonia.shared.api.schedule.ClusteredTask`: a stable name (the job's `SweepHeartbeat` tag), a schedule (a cron expression evaluated in UTC, or a fixed interval with an initial delay), and the `Runnable` to call.
It is a value rather than an interface to implement, so one class such as `CommunicationSweep` can contribute two tasks and keep a third method on `@Scheduled`.
One adapter in `dev.axonia.shared.adapter.in.schedule` registers every `ClusteredTask` bean with Quartz as its own job, through one generic job class marked `@DisallowConcurrentExecution`, so a task never overlaps itself anywhere in the cluster.
A job's body is unchanged by this decision: it still enters `OrganizationScope` or `SubjectScope` around each unit of work, and still reports through `SweepHeartbeat`.

**The schedule survives a restart.**
Triggers are stored in Postgres, and a starting instance replaces a stored trigger only when its definition changed, so a deploy no longer resets a job's timer.
A run missed while no instance was up fires once when one comes back, never once per missed slot.
Jobs whose task no longer exists are deleted on start.

**Quartz has its own schema and its own pool.**
Its tables live in a `scheduler` schema, created by an open migration that both editions run.
They hold no tenant data and no personal data (a job's data map stays empty), so they carry no row-level security and sit outside every guard that inspects the `public` schema.
Quartz connects as `axonia_app` through a small dedicated Hikari pool, never through `OrganizationAwareDataSource`, so its row locks can never starve request handling and no new database role or secret exists.

**Tests never start the scheduler.**
`spring.quartz.auto-startup=false` in every test context replaces the `axonia.*.enabled=false` flags of the jobs that move, which existed only because a scheduler kept alive by Spring's context cache ticked mid-assertion.
`axonia.communication.sweep.enabled` stays, because it still gates the drain, which remains on `@Scheduled`.
Tests call a job's method directly, as they call `tick()` today.

## Context

Until now every scheduled job assumed one instance, and ADR-0027 made the outbox safe for a second one.
That is no longer the situation: either edition can run several backend instances.

Two instances each fire every `@Scheduled` method on their own clock.
For most jobs that is harmless because their writes are idempotent.
For `StandingRenewalTick` it is not.
Both instances fire at 03:20, and once one of them has saved a PENDING charge, the other adopts it through `termInFlight` and presents it to Paddle as well.
Paddle honours no idempotency key, and the listing lookup that `PaddleClient` uses as its guard can come back stale, so the two calls are exactly the race that guard is weakest against.

A second problem is independent of the instance count.
`@Scheduled` timers live in memory and restart with the process.
`BillingCollectionSweep` waits 24 hours before its first run, so it runs only if an instance stays up for a full day, and a deploy inside that window silently postpones it again.
`StandingRenewalTick` is a cron, so a deploy that has no instance running at 03:20 skips that day's renewals entirely, with nothing in the logs.

The options weighed:

- **ShedLock** (a lock table and an annotation) or **a Postgres advisory lock** stop two instances running a job at once.
  Neither persists a schedule, so neither fixes a deploy resetting a timer or skipping a cron slot.
- **Kubernetes CronJobs** would move scheduling outside the application, but an installation may not be allowed to create Jobs, and neither the Compose install nor the Cloud's host has an equivalent.
- **Quartz with a clustered JDBC job store** gives exactly-once firing across the cluster, persisted triggers and misfire recovery.
  It is a standard Spring Boot starter.

## Consequences

- A cluster-wide job fires on exactly one instance per slot, whatever the replica count, in both editions.
- A deploy no longer resets an interval timer or skips a cron slot; a missed slot fires once on recovery.
- Several backend replicas are safe for scheduled work.
  More than one Self-hosted replica still needs `rateLimit.store=redis` and non-local media, for the reasons in the chart's values.
- The sweep deadman (`axonia.sweep.last.success.seconds`) is still a per-process gauge, but only one instance now runs each cluster-wide job, so the others' gauges never advance.
  Its alert reads `time() - max by (sweep) (...)` across instances instead of per instance; a per-instance rule would page on every instance that did not win the trigger.
- Domain modules depend on a kernel type, not on Quartz; replacing Quartz touches one adapter.
- A new cluster-wide job is a new `ClusteredTask` bean; a new per-instance job remains a plain `@Scheduled` method, and choosing between them is a question of whether two instances doing it at once would be wrong.
- The Self-hosted migration chain gains the `scheduler` schema on upgrade, so the database owner the installation runs migrations as needs the right to create a schema in its database.

## Trade-offs

- About eleven Quartz tables and a second schema are new operational surface, and the schema guards that compare the editions must be taught to cover `scheduler` as well as `public`.
- Quartz fires a cluster-wide job on whichever instance acquires the trigger.
  During a rolling deploy an old instance can acquire a job that only the new code defines; it finds no task under that name, logs it, and the next slot runs normally.
  For the daily cron that is one lost slot in a narrow window, accepted rather than adding version fencing.
- Quartz serialises at least its own lock rows through `SELECT ... FOR UPDATE` on `qrtz_locks`.
  At a handful of jobs firing minutes or hours apart that cost is negligible.
- Quartz guarantees one instance runs the renewal tick.
  It does not stop a charge being presented at the same moment by another path, such as a purchase or a retry; whether those can reach the same charge is checked separately, and closing it would be a row lock on the charge, not more scheduling.

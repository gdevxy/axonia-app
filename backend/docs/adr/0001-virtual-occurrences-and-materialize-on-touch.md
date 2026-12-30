# ADR-0001: Virtual occurrences and materialize-on-touch for session scheduling

- **Status:** Accepted
- **Date:** 2026-06-14
- **Scope:** `dev.axonia.events` (backend events bounded context)

## Decision

The events context replaces the explicit **"materialize on demand"** model (one stored
pending session, brought into being by an explicit member gesture) with a **virtual
occurrence** projection plus **materialize-on-touch**:

1. **Virtual occurrences.** Future cadence dates for an active series are *projected*
   — computed from cadence across a requested `[from, to)` window — and never
   persisted. A `GET /communities/{slug}/schedule?from=&to=` endpoint returns the
   union of real `Session` rows and these projected ghosts as a single `ScheduleEntry`
   list. PAUSED and ENDED series project no occurrences.

2. **Materialize-on-touch.** A ghost becomes a real `Session` row the first time any
   action targets it, via the idempotent `ensure(series, occurrenceDate)` operation
   (find-or-create). The domain never creates sessions ahead of need; there is still
   no background scheduler.

3. **Occurrence anchor (`occurrenceDate`).** Every series session gains a
   `LocalDate occurrenceDate` field — the cadence slot it occupies. This is immutable
   once created. The unique constraint on the session table changes from
   `(tenant_id, series_id, scheduled_at)` to `(tenant_id, series_id, occurrence_date)`,
   so a rescheduled session (updated `scheduledAt`, same anchor) keeps its identity
   and no ghost reappears at the original date. The domain enforces that a series
   session must have an anchor and a one-off must not.

4. **Nullable `seriesId` and required title for one-offs.** Sessions may now have
   `seriesId = null`, making them stand-alone **one-off sessions** that belong to no
   series. A one-off carries a required `title` (series sessions derive identity from
   their slot content). One-off creation is gated by the `canStartSeries`
   contribution-policy axis.

5. **`SKIPPED` status.** A new session status distinct from `CANCELLED`. An organizer
   marks a cadence slot `SKIPPED` to record that the occurrence will not happen; the
   stored row suppresses the ghost for that anchor. `CANCELLED` remains the status for
   a fully materialized session that gets called off.

6. **Domain events.** `SessionRescheduled`, `SessionSkipped`, and `SessionCancelled`
   domain events are emitted on the corresponding organizer actions; no consumers
   exist yet. They are the seam for a future notifications/calendar-integration epic.

## Context

The previous model was designed to avoid a stale wall of empty future sessions:
`SessionService.materialize(seriesId)` created exactly one pending session, on demand,
via a unique constraint on `(tenant_id, series_id, scheduled_at)`. The explicit "Open
next session" gesture was the materialization trigger.

This model had three structural gaps identified in
[[docs/roadmap/0011-flexible-visible-schedule]] and validated in its design:

- **No visible horizon.** Only the single next real session was ever stored, so
  nothing could paint a calendar or agenda — the rhythm was opaque ahead of "the next
  one."
- **No reschedule, only cancel.** A session tied to `scheduled_at` could be cancelled
  but not moved; a rescheduled date produced a duplicate pending session or collided
  with the unique constraint, giving organizers no clean way to shift a single
  occurrence around a holiday.
- **No one-offs.** `seriesId NOT NULL` made it structurally impossible to create a
  stand-alone session (a guest talk, a special event) outside any series.

The challenge stated in the roadmap was to add all three without handing the leader
back a calendar to administer — reversing the labor-reduction the original model
achieved. The virtual occurrence design preserves the no-wall property: nothing is
stored until acted on; the schedule view is painted from cadence math, not from rows.
What changed is that the materialization gesture is now **implicit** (the first action
on any ghost), rather than explicit ("Open next session").

## Consequences

- **A visible schedule is now possible.** The merged schedule read paints any date
  window with real rows and projected ghosts; the month calendar and rolling agenda
  views follow from this.
- **Reschedule is clean.** Moving `scheduledAt` while keeping `occurrenceDate` fixed
  means one row, one identity, no ghost duplication. The occurrence anchor is the
  stable key; the calendar time is mutable organizer data.
- **One-off sessions exist.** The nullable `seriesId` + required `title` design gives
  one-offs a first-class place in the model without a degenerate "series of one."
- **The no-background-scheduler property is preserved.** The domain never eagerly
  creates sessions; projection is pure computation bounded by the requested window.
- **`SKIPPED` is a durable suppressor.** A skip is not a gap; it is a stored decision
  that survives across reads and prevents a ghost from reappearing at the same anchor
  — distinct from a `CANCELLED` session, which was real content that got called off.
- **Domain events provide a notifications seam.** `SessionRescheduled`,
  `SessionSkipped`, and `SessionCancelled` are ready for a future consumer to notify
  attendees or push calendar updates without requiring changes to this context.
- **The product doc is updated.** [[docs/product/events]] no longer describes sessions
  as "materialized on demand by an explicit member action"; it describes the virtual
  horizon + materialize-on-touch model.

## Trade-offs

- **Projection cost is bounded but real.** Computing occurrences across a window does
  CPU work proportional to the window width and the number of active series. Bounded
  by the requested `[from, to)` range; no open-ended projections are ever triggered.
  `AD_HOC` series project nothing.
- **UTC-only, for now.** Timezone handling is unchanged from the previous model:
  all times are stored and projected in UTC, and `preferredTime` is a UTC hint.
  Timezone-aware scheduling is a later concern not introduced here.
- **Anchor immutability adds a CHECK constraint.** Enforcing that series sessions
  always have an `occurrenceDate` and one-offs never do requires a database-level
  CHECK — a small schema invariant that pays for itself by preventing ghost
  re-emergence and making the identity rule unambiguous without application-layer
  guards.
- **Implicit materialization changes the mental model.** The "Open next session"
  gesture was explicit and visible; materialize-on-touch is implicit and happens
  inside any first action. This is simpler from the member's perspective but shifts
  where "the session was created" is observable — from a button press to any first
  contribution event.

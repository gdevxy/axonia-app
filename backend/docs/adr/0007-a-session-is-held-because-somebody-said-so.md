# ADR-0007: A session is held because somebody said so, not because the clock moved past it

- **Status:** Accepted
- **Date:** 2026-08-02
- **Scope:** Backend
- **Roadmap:** [[docs/roadmap/0047-a-voice-for-the-session.md]]

## Decision

**`SessionStatus.HELD` is a stored value an organizer sets by answering one question - did this happen? - not a comparison against the current time.**
`sessions` gains `closed_at`, the instant that answer was given, and `wrap_up_release_at`, the instant the wrap-up mail is due.
The three call sites that used to derive "held" from `scheduledAt <= now` now read the stored status instead.

`SessionService.close(sessionId, request)` is the one place that answer is recorded.
It refuses a session already closed (`closedAt != null`) or already cancelled, and refuses a session that has not yet started (`scheduledAt.isAfter(now)`).
Given those guards, exactly one of two things happens:

- **`held = true`** stamps `closedAt = now` and moves the session to `HELD`, with `wrapUpReleaseAt` set to `closedAt` plus the community's configured grace period (default 48 hours) - the instant the wrap-up mail becomes due, not the send itself.
- **`held = false`** stamps `closedAt = now` and runs the *same* `cancelSession` routine `SessionService.cancel` uses for an upcoming session called off in advance: every slotted, not-yet-`DONE` topic returns to the backlog, the session is saved as `CANCELLED`, and `SessionCancelled` is published.

No third status was added for a session that fizzled with nobody saying so.
`SKIPPED` already means something else entirely - a rhythm decision made on a series occurrence before it exists as content, refused outright on a past date - and `CANCELLED` already means "a real session, called off".
Routing the "no" answer through the existing cancel path, rather than adding a state to distinguish it, recovers the distinction for free: `closedAt > scheduledAt` says the answer came after the date had passed, telling "called off in advance" apart from "fizzled and nobody said so" without a new column or a new enum value.

**A derived state remains, deliberately not a column: "awaiting close" is `status = SCHEDULED AND scheduledAt < now`.**
It is a query, read by the organizer-nudge producer and by the session page to decide whether to show "did this happen?"; storing it would mean a background job writing rows purely to record that time has passed.

## Context

Before this change, `SessionMapper.isHeld` computed "held" as "not cancelled, not skipped, and `scheduledAt <= now`".
Nothing was stored and nobody asserted anything - a session was held because the clock moved past it.
That was tolerable for rendering a page: worst case, a page briefly called a session held a few minutes early or late, and nobody was harmed by it.

It became unacceptable the moment this feature needed to mail a community about it.
Sending several hundred people "here is what happened at Tuesday's session" off a timestamp comparison means eventually sending that mail, under axonia's name, for a session that quietly did not happen - the organizer was out sick, the room was double-booked, nobody showed - with a list of talks nobody gave and a recording link to nothing.
A wrap-up needed a real fact to hang off, not an inference from the clock, and the only source of that fact is a person who was there.

This forced a guard change that had nothing to do with mail at all.
`cancelSession` (reached through the dedicated cancel endpoint) refused whenever `isHeld()` was true, and under the old definition `isHeld()` meant "in the past" - so a session that had drifted past its scheduled time could never be cancelled, whether or not it actually happened.
Once `HELD` became something an organizer asserts, a past session that nobody has answered for is still `SCHEDULED`, and cancelling it is now permitted - which is exactly the "no, it did not happen" answer this feature needed a way to record, recovered as a side effect of fixing the guard rather than as a new capability bolted on separately.

An earlier draft of this design proposed a fourth status, `DIDNT_HAPPEN`, for exactly this case.
It was rejected: the enum already carried two ways of saying "no session happened on this date" (`SKIPPED` for the series-rhythm case, `CANCELLED` for a real session called off), and a third near-synonym would have added a state without adding a distinction that `closedAt > scheduledAt` does not already make for free.

## Consequences

| State | Stored | Meaning | Message this feature sends |
| --- | --- | --- | --- |
| `SCHEDULED`, future | yes | Upcoming | `SESSION_UPCOMING`, within the community's lead time |
| `SCHEDULED`, past | yes | Awaiting an answer (derived, not a column) | `SESSION_AWAITING_CLOSE`, to the facilitator and organizers |
| `HELD` | yes | An organizer confirmed it happened | `SESSION_WRAP_UP`, at its release instant |
| `CANCELLED` | yes | Called off, whenever the answer came | none |
| `SKIPPED` | yes | A beat of the cadence not run; unchanged by this ADR | none |

- `recordFollowUp` (adding notes and a recording link) now requires the stored `HELD` status via `requireHeld`, rather than merely "the date has passed".
  A session an organizer has not yet confirmed happened cannot collect a follow-up note, closing a gap the old clock-based check left open: previously any session past its date admitted a follow-up whether or not anyone had confirmed it occurred.
- `setWrapUpRelease` lets an organizer move the wrap-up's release to any instant once the session is `HELD` - "send it now", "send it Friday", or `null` to suppress the wrap-up for that session permanently - all through the one `wrapUpReleaseAt` column, with no separate scheduling concept to keep in sync with it.
- A session's history is now auditable in a way it previously was not: `closedAt` is a fact, not a derivation, so "when was this confirmed, and by implication, when did the organizer actually get around to it" is answerable from the row itself.
- The distinction this ADR recovers without a new state - `closedAt > scheduledAt` - is available to community-health reporting later without a schema change, should "sessions that fizzled versus sessions called off in advance" ever become a signal worth surfacing.

## Trade-offs

- A session that genuinely happened but whose organizer never answers "did this happen?" stays `SCHEDULED` forever, generating no wrap-up and, without the two-attempt nudge this feature also ships, no further reminder either.
  The state is technically correct - nobody asserted it happened - but it means a member who was not there may never learn a real session occurred, which is precisely the population this feature exists to reach.
  This is accepted as a known limit; the persistent, escalating version of the reminder belongs to the in-app notification centre, deliberately out of scope here.
- Two guard behaviours changed together in one release: what "held" means, and what cancel refuses.
  They could not be shipped separately without an interim state where the guard's meaning and the mailed feature's assumption about it disagreed, so this ADR records both as one decision rather than pretending the guard change was incidental.

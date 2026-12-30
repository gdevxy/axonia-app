# Roadmap: Sessions and segment sign-up

- **Status:** Shipped
- **Stakeholders:** Member (primary), CoP Leader (secondary)
- **Theme:** Motivation & participation (and Meetings & cadence)
- **Date:** 2026-06-06
- **Progress:** Shipped across three passes. Phase 1 (2026-06-07) laid the floor —
  the `events` aggregate remodelled to Session → Section → Slot, the member
  contribution loop running again (volunteer to present / add a slot / withdraw, with
  the last-presenter withdraw rule), and `recognition` repointed from
  `SESSION_PRESENTED` to `SLOT_PRESENTED`, unblocking 0004. **Organizer-configurable
  session structure** (2026-06-07) lets an organizer shape a series' default structure
  (ordered sections, each with a format + optional title + time budget, drag-reorder)
  so sessions materialize pre-shaped and editable later, with a per-section budget bar
  on the member feed. **Backlog topic → open-slot pull** (2026-06-08) lets a member
  pull a wanted topic into a session — presenting it themselves or, as an organizer,
  queuing it as an open slot — completing the topic lifecycle so a pulled topic that
  loses its slot reverts to the backlog. All captured in [[docs/product/events]]. The
  configurable community contribution policy (organizers-only ↔ open-to-members) is
  carved out into its own item, [[docs/roadmap/0010-configurable-contribution-policy]];
  co-presenter UI polish remains a minor fast-follow.

## Problem / Opportunity

The events context was remodelled on the backend: an Event that one **host** owned
end-to-end became a **Session** that holds an ordered list of **Segments**, each
with a format, zero-or-more presenters, and an optional backlog topic. The
member-facing surface never followed — it still assumes the single-host event, so
the member loop is currently broken outright (the Upcoming feed 404s). Beyond the
breakage, the old shape set a high bar to contribute: to add anything to the
cadence you had to claim and run a *whole event*. The remodel makes a much smaller
unit possible — a member could sign up to present a single fifteen-minute segment
of a session someone else also contributes to — but no surface lets them see or do
it. The opportunity is to lower the unit of contribution from "host an event" to
"take one segment."

## Why it matters

The scarcest thing in a CoP is a Member willing to put their name on something. A
whole-event commitment asks for confidence and time most peripheral members don't
feel they have, so contribution concentrates in a few heroes — exactly the
single-point-of-failure that kills cadence when they burn out. Letting a member
own just one segment lowers both the competence threshold and the time cost of a
first "yes," which is the honest lever here: more first-time and repeat presenters,
and sessions that aren't carried by one person. That is a leading indicator of
distributed, non-hero-dependent participation — not a hard-dollar outcome, and not
a guarantee (smaller asks help adoption but don't manufacture intrinsic
motivation). There is also a floor obligation underneath the opportunity: the
member loop is broken today and must work again against the new model.

## Sketch

A member-facing surface for the remodelled events context. A session shows its
structure — its ordered segments, each as a format with its presenter(s) and any
attached backlog topic — and a member **signs up to present a segment** rather than
claiming a whole event. Organizers shape a series' **default structure** so
materialized sessions arrive pre-shaped instead of empty. The existing Upcoming /
Backlog / attendance loop carries over, re-pointed from events to sessions. Shape
only — the depth of each piece is for the later design pass.

## Open questions

- Where is the line in the UI between the session **facilitator** (session-level
  owner) and a segment **presenter** — are they separate acts, or does taking the
  first segment make you the de-facto facilitator?
- Does a round-table / discussion segment (no presenters) need a different
  affordance than a talk segment with a named presenter?
- The default-structure editor: organizer-only, and how much structure before it
  tips into bureaucracy? (Echoes 0002's "how much agenda before it's overhead.")
- How does pulling a backlog **topic** into the segment you're signing up for
  surface to the member?
- What is the empty-session state — when nobody has signed up yet, does the slot
  read as claimable, joinable, or something else?
- Does lowering the bar to a single segment risk fragmenting sessions into many
  incoherent slivers? What keeps a session a *session* rather than a pile of parts?

## Success signal

More distinct members present across a community's sessions (contribution spreads
beyond the usual hosts), sessions regularly carry more than one segment, and the
member loop simply works again on the new model. Watch the breadth of who
contributes, not a vanity attendance count.

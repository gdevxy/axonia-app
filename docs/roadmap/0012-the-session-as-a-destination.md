# Roadmap: The session as a destination

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** Meetings & cadence
- **Date:** 2026-06-14

## Problem / Opportunity

`0011` made the schedule **visible** — a month calendar and a rolling agenda — but a
scheduled session is still not a place you can *go*. A calendar entry looks
inert: you can see it, but you can't click it to land on the session, and you can't
act on it where it sits. Managing the rhythm still means leaving the schedule for
buttons elsewhere — the "+ One-off session" entry point to create, and opening a
session and editing a date field to move it. Meanwhile the **Upcoming** feed renders
each session's section → slot structure inline, duplicating in a long scroll what the
agenda already lists. The Leader is asked to think in two places — a schedule that
shows the plan but can't be touched, and a feed that shows the detail but not the
horizon — and a Member has no single, linkable "this session" to land on.

## Why it matters

The schedule is where a Leader already looks; making it the surface they also *act*
on is the lowest-effort version of managing cadence — drag an occurrence to a new
date, right-click a day to drop a one-off — which is exactly the invisible-labor
reduction the events context exists to protect. For the Member, a session that is a
real, linkable destination is a cleaner place to say yes than scrolling a feed: the
agenda is the "what's next" scan, the event page is the "sign me up" detail. Honest
framing: this is an **interaction-coherence and effort** bet (one surface to see *and*
move *and* contribute, fewer detours), not a hard-dollar outcome. The risk to design
against is the same one `0011` named — direct manipulation must not turn the schedule
into a calendar the Leader is obliged to hand-tend.

## Sketch

Make the **session a first-class destination** reached straight from the schedule.
Clicking an agenda or calendar entry opens an **event page** — the per-session
section → slot view the Upcoming feed renders today, now a real, linkable page. The
page is **time-aware**: a future session behaves as Upcoming does (sign up, add slots,
pull from backlog); a past / `HELD` one shifts to **capturing resources against its
slots**. Direct manipulation replaces buttons on the calendar itself: select a day
and right-click to create a **one-off**, drag a scheduled occurrence to a later date
to **reschedule** — no opening-and-editing detour. With the agenda serving as the
list and the event page as the detail, the standalone **Upcoming** view dissolves
rather than being deleted. Shape only — which gestures, and how much lives on the page
vs. the calendar, is for the design pass.

## Open questions

- **Boundary, not new storage:** capturing resources on a past session's slots is the
  [[docs/product/knowledge-capture-and-discovery]] context's *capture-from-session*,
  **surfaced** on the event page at slot granularity — events must not grow artifact
  storage. What's the cleanest composition seam, and is slot-level capture a new shape
  for that context or just a finer-grained entry point to what it already does?
- Does the Member loop genuinely survive the dissolve of Upcoming — is the agenda a
  good-enough "what's next, sign me up in 20 seconds" scan, or does losing the inline
  feed quietly raise friction for the peripheral Member?
- Drag-to-reschedule and right-click-to-create are direct manipulation of *cadence*.
  How do they coexist with materialize-on-touch and "cadence is a hint" — does a drag
  materialize the ghost on drop, and does it make that date authoritative (the same
  reschedule semantics `0011` already defined, just triggered by a gesture)?
- What does the event page show for a **virtual occurrence** (a ghost not yet
  materialized) vs. a real session — is the page itself a materialize-on-touch trigger?
- Where's the line between this and `0011`: is direct manipulation an *extension* of
  the schedule view, or does the event page warrant its own design pass first?
- Past vs. future is a clean split today, but what does a session being **edited right
  up to its time** (or just after) do to the contribute → capture transition?

## Success signal

Leaders move and create sessions from the schedule itself rather than from separate
buttons (drags and right-click creates replace "+ One-off" and open-then-edit), a
session is something you can link someone to, and the Member sign-up loop holds up —
no drop in per-session sign-ups — once it lives behind an agenda click instead of in
an inline feed.

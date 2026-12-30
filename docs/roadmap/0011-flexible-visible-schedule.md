# Roadmap: Flexible, visible session schedule

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** Meetings & cadence
- **Date:** 2026-06-13

## Problem / Opportunity

The events context deliberately treats **cadence as a hint** and **materializes one
session at a time, on demand** — to keep "the next session happens" the default and
avoid a stale wall of empty future sessions. But real communities hit holidays and
meeting conflicts: a single occurrence needs to **move**, not just be cancelled and
re-materialized at the wrong date. And there is no way to place a genuine **one-off**
session, nor to *see the rhythm ahead* — because only the next session is ever real,
nothing can be painted across a month or a year. The schedule is at once **rigid**
(you can cancel an occurrence but not reschedule it) and **invisible** (no horizon to
look at). The Leader is left working around the product to keep the cadence sane.

## Why it matters

A predictable, visible rhythm is a CoP's heartbeat. When the next session collides
with a holiday and the only moves are "cancel" or "leave it at the wrong time,"
cadence breaks and peripheral members quietly lose the thread. Letting a Leader move
or skip a single occurrence — and letting anyone see the plan ahead — protects the
rhythm with less friction. Honest framing: this is a **cadence-resilience and
experience** bet (fewer broken or awkwardly-timed sessions, a rhythm members can rely
on), not a hard-dollar outcome. It also carries a real risk to design against (see
open questions): handing the Leader back a **calendar to administer** is exactly the
invisible labor the materialize-on-demand model was built to delete.

## Sketch

Make the schedule a first-class, viewable thing. A single occurrence can be
**rescheduled or skipped** (around a holiday or conflict) while still belonging to its
series; **one-off sessions** can be placed outside any series. Surface the plan as
**calendar** (year / month / week) and **timeline** views, so the rhythm is legible
ahead of time rather than only "the next one." Crucially, preserve the low-effort
default — the schedule must not become a calendar the Leader is forced to hand-tend.
Shape only; how much is *projected* from cadence vs. *materialized* is for the design
pass. Note: attaching documents/artifacts to slots on past sessions is deliberately
**out of scope** here — that belongs to
[[docs/product/knowledge-capture-and-discovery]].

## Open questions

- The crux: how do we add reschedule / skip / one-off **without** re-burdening the
  Leader with a calendar to administer — the labor materialize-on-demand removed?
- A calendar/timeline needs something to paint. Does that force **projecting**
  occurrences from cadence ahead of materialization, or **pre-materializing** a
  horizon? What's the lightest thing that fills a view honestly?
- Is a moved/skipped occurrence still part of its series (a **deviation**), or does
  moving it detach it? How does a skip interact with the computed "next" date?
- One-off sessions: fully **independent** of any series, or a degenerate series of
  one? What does the member loop (backlog pull, sign-up) look like with no series
  behind the session?
- How do explicit reschedules coexist with "cadence is a hint, not a rule"? Does a
  manual move make the date **authoritative** for that one occurrence?
- Moving a session people have signalled attendance on implies **telling them** — but
  reminders/calendar integration are an explicitly later epic. Where's the seam?

## Success signal

Fewer sessions cancelled outright around holidays and conflicts (they get **moved**
instead), Leaders stop steering the rhythm in tools outside axonia, and a member can
answer "when are the next few sessions?" straight from the product. Watch **cadence
resilience** — rhythm sustained through disruption — not a vanity attendance count.

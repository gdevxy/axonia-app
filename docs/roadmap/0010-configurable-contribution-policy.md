# Roadmap: Configurable contribution policy

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** Motivation & participation
- **Date:** 2026-06-07
- **Origin:** Carved out of [[docs/roadmap/0009-sessions-and-segment-sign-up]] —
  its first phase shipped with the contribution gate hard-coded, leaving "who may
  contribute" as the open governance slice.

## Problem / Opportunity

Today the rule for *who may shape and contribute to a cadence* is hard-wired.
Starting and shaping a series is organizer-gated; signing up for a slot is open to
any member. That one fixed split is baked into the events surface. But communities
genuinely differ: some want a tightly curated cadence where organizers own the
structure and vet what goes on the agenda; others want a fully open, member-driven
cadence where anyone can propose and shape. There is no way for a community to
choose its own stance. The opportunity is a **per-community contribution policy**
that moves the gate — from organizers-only toward open-to-members — across the
whole contribution surface, instead of a single behaviour every community is forced
into.

## Why it matters

The right level of openness is community-dependent and shifts over a community's
life. A young or low-trust community often needs organizer curation to establish
quality and a dependable rhythm; a mature, high-trust one is throttled by that same
gate and thrives on member ownership. A single hard-coded policy quietly caps one
of the two — either it suppresses participation in communities ready for openness,
or it lets quality drift in communities that needed a firmer hand. Making the
stance configurable lets each Leader tune the trade-off for *their* community, and
re-tune it as the community matures, without waiting on a code change.

## Sketch

A community-level setting, managed by an organizer, that names the community's
contribution stance — e.g. *organizers-only* ↔ *open-to-members* — and is read
wherever someone shapes a series or claims a slot. The events surface consults the
policy instead of applying a hard-coded organizer check, so the same screens behave
differently per community. Shape only; the depth of each axis is for the later
design pass.

## Open questions

- One global stance, or separate axes — who may *start* a series vs who may *shape*
  its structure vs who may *claim* a slot? A single toggle is simpler; per-axis is
  more honest about how communities actually differ.
- What is the default for a brand-new community — curated (organizers-only) or open?
- Does changing the policy affect in-flight series and already-materialized
  sessions, or only ones created afterwards?
- Where does the policy live — the **community** context (it is a community
  governance setting) or the **events** context (it governs events behaviour)?
  Whichever owns it, the other reads it; that boundary needs to be drawn cleanly.
- How does the member experience degrade when someone hits a gate they cannot pass
  — does the affordance simply not appear, or does it read as "ask an organizer"?

## Success signal

Communities actually use both stances — some run curated, some run open — and the
organizer-gate is no longer hard-coded in the events surface. Watch whether turning
on the open stance in communities ready for it widens the set of distinct
contributors *without* a matching rise in quality complaints; that is the trade-off
this feature exists to let each community make for itself.

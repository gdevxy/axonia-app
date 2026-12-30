# Roadmap: Operational work items - tasks a community tracks to done

- **Status:** Shipped
- **Stakeholders:** CoP Leader of an operational guild (primary); Member as the person who owns and does the work (secondary)
- **Theme:** Operational practice / getting work done together (a mode the current theme catalog, built around knowledge-sharing, does not name)
- **Date:** 2026-07-21

> **Shipped (core).** The action-item lifecycle and its credit-into-expertise ingestion are
> live; the recognition / My-Impact surface and the expertise-tier weighting of completed work
> are deliberately deferred (see below).

## Shipped

Introduced `TopicKind.ACTION` as a third, work-shaped kind alongside `REQUEST` and `OFFER`, reusing the backlog rather than a new aggregate.
An action item carries an **assignee** (optional owner, distinct from the proposer), an optional **due date**, and an optional **origin session** (the held session an action point was captured from).
Its done-state is session-decoupled: holding a session that carried it **releases** it back to the backlog (re-pullable) instead of closing it, and it reaches `DONE` only through an **explicit close**, which credits the assignee in the expertise graph (a `COMPLETED` signal) and drops any upcoming slot.
Surfaces: a work-styled badge with an assignee chip and overdue-aware due date on the backlog, a kind filter, and a "+ Action point" capture control on a held session.

## Deferred (open for a product decision)

- **Recognition / My-Impact surface.** Closed action items are not yet listed on a member's My-Impact profile.
  That surface is read-time-pull, not event-driven, and building it raises two questions to settle first: is completed operational work **loveable** by peers, and should a zero-love closed item appear at all (slots and artifacts only surface once loved)?
- **Expertise-tier weighting.** A `COMPLETED` signal currently surfaces as *recent evidence* on the expertise graph but is not given its own summary count and does not elevate a member's tier.
  How completed operational work should weigh against presenting a talk (the spec said "just like presenting a talk", but was silent on tiers, and there is a real dilution risk) is left open.

## Problem / Opportunity

Axonia models a community's backlog as meeting fuel.
Every topic is a `REQUEST` ("I'd like a session on X") or an `OFFER` ("I could present Y"), and both resolve the same way: they get pulled into a slot and become a talk in a session (`PROPOSED` -> `SCHEDULED` -> `DONE`, welded to the session lifecycle).
That fits a knowledge-sharing CoP, but a highly operational community does not primarily produce talks - it produces work.
A Green IT Guild reviewing services for energy efficiency thinks in items like "review service X's carbon footprint" or "audit the CI pipeline's energy use": each has an **owner** and a **done-state** that has nothing to do with whether a meeting happened.
Today such a guild has to bend the talk-shaped backlog to fit, or keep its real work in Jira and leave Axonia as a sharing-only side channel.
The operational-guild Leader has no home in the product for the community's actual unit of practice.

## Why it matters

It widens who Axonia serves - from knowledge-sharing CoPs to operational, delivery-flavoured guilds - inside one tool, so the guild's real work lives where its people, expertise, and recognition already are.
Be honest about the value: this is a better-fit experience and stickiness, not a hard-dollar ROI claim, and there is a real risk of drifting toward being a worse Jira.
The bet is that a lightweight, community-native action item - tied to the same members and the same expertise and recognition surfaces - is worth more to a guild than a generic tracker precisely because it is not trying to be Jira.

## Sketch

Introduce an operational work item as a first-class citizen **alongside** the request/offer topic, not as a third `TopicKind` bolted onto the talk lifecycle - a task does not want to become a slot, and forcing it through `SCHEDULED`-via-slot / `DONE`-via-session-held would fork a currently clean model.
A task carries an owner (assignee), a done-state independent of any session, and optionally a due date; it can still be raised or reviewed at a meeting, but its life does not require one.
Keep it deliberately minimal - a reviewable, closable action item - and resist the pull toward full issue-tracker scope (sub-tasks, workflows, sprints, boards).

## Open questions

- **Stakeholder scope (the load-bearing fork).** Is this for a Leader who wants Axonia as the guild's operational hub - assignees, done-tracking, due dates (direction A, which this brief assumes) - or something lighter: a way to capture "things we should look at" with no owners or tracking (direction B)? A "task to review" reads as A.
- **Where does it live?** A new concept inside the events context, or its own bounded context? Coupling it into the talk-shaped Topic model is explicitly rejected as the wrong shape.
- **Credit.** Does completing a review earn a member expertise/recognition the way giving a talk does, or is operational work deliberately uncredited?
- **The Jira line.** What is the smallest useful version, and where is the boundary that keeps this from becoming a second-rate issue tracker?
- **One backlog or two?** Does an operational guild want tasks and talks in one backlog view, or on separate surfaces?

## Success signal

An operational community runs a full cycle of its real work - create a review task, assign it, close it - inside Axonia without exporting to another tracker, and members can see who is doing what.
Leading indicator: operational-flavoured communities create and close tasks at a meaningful rate, not just propose talks.

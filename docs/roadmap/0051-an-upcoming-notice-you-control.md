# Roadmap: An upcoming notice you control

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary, they decide whether a session announces itself) · Member (secondary, they receive it or do not)
- **Theme:** Communication & reach
- **Date:** 2026-08-02

> **Why this exists.** Surfaced during [[docs/roadmap/0050-a-wrap-up-worth-opening]], while making production watermark-driven.
> The behaviour that exposed it is recorded in that design's "Known limits" and is deliberately accepted there.

## Problem / Opportunity

The upcoming notice is the last message in the product that sends because an instant arrived, rather than because somebody decided it should.

Its due instant is derived: `scheduled_at - lead_days`, computed per community.
Nothing stores an intent, so nothing can express one.
An organizer cannot suppress a notice for a session that does not warrant one, cannot bring it forward, and cannot send it late for a session that was scheduled at short notice.

That gap became visible once production stopped re-deriving a rolling window every tick.
A session created inside its own lead window - a backfill, or a session scheduled for tomorrow when the community's lead time is three days - has a due instant already in the past, so it never announces itself.
That outcome is correct: announcing a session three days ahead is meaningless when it was created one day ahead, and a backfilled past session must obviously not announce itself.
What is wrong is that it is an accident rather than a choice, and a silent one: the organizer is never told that no notice will go, and has no way to say "send it anyway".

The same shape applies in reverse. A session rescheduled so its due instant moves backwards past the production watermark also goes quiet, for the same invisible reason.

## Why it matters

[[docs/roadmap/0050-a-wrap-up-worth-opening]] replaced the wrap-up's control precisely because a surface that reports a state it cannot be sure of, and offers actions it cannot honour, is worse than no surface.
The upcoming notice still has the older shape: an invisible timer, no state, no override.

There is also a symmetry argument that is not merely tidiness.
A session has exactly two moments that reach out, before and after.
Today one of them is an asserted intent an organizer governs and can preview, and the other is a clock comparison nobody can see.
An organizer has no reason to expect those two to behave differently, and nothing in the product explains why they do.

## Sketch

The upcoming notice gets the same three-way control the wrap-up already has: do not send, send at a chosen time, or send now.
The choice is stored on the session rather than derived, which is what makes a state reportable at all, and the producer's due instant becomes that stored instant.

The default is the honest one: the natural instant (`scheduled_at - lead_days`) when it is still in the future, and off when it is not.
So a session created in good time behaves exactly as it does today with nobody touching anything, and a session created late is visibly off rather than silently quiet.

Everything the control needs already exists after 0050: the outcome port that distinguishes queued from sent, the four-state derivation, the status-card pattern, and the preview that renders the real message through the real renderer.
This is that machinery pointed at a second message type, not a new mechanism.

## Open questions

- Should scheduling be bounded by the session's own start instant? A notice that arrives after the session has begun is not a notice. A hard bound is simple; a warning is more permissive.
- What happens to a stored intent when the session is rescheduled? Recomputing silently overrides an organizer's explicit choice; leaving it alone can strand a notice after the session.
- Does the awaiting-close nudge want the same treatment, or is an organizer-only reminder better left automatic?
- Should a session created inside its own lead window default to off, or to "send now" pending confirmation? Off is quieter; the alternative surfaces the decision at the moment the organizer is already thinking about the session.

## Success signal

An organizer who wants a notice for a late-scheduled session can send one, and an organizer who does not want one for a routine session can say so.
No session goes quiet without the product saying it will.

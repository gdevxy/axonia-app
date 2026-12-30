# ADR-0064: A room can be sent a message it missed

- **Status:** Accepted
- **Date:** 2026-12-10
- **Scope:** Repository-wide (the `communication` bounded context, with `events` as the sender that decides what may be caught up)
- **References:** [[docs/adr/0002-hexagonal-architecture-with-ddd]]

## Decision

**Where a chat post goes is decided when the message is sent, with one exception: a leader may later ask for one named room that missed it, and that room's own delivery is then written on the existing outbox.**

- The catch-up applies only once the message's chat placeholder has settled as fanned out or as having had no destination.
  A placeholder stopped by the organization kill switch or the subject's own switch means the post was deliberately not made, and no room is offered.
- A room with no delivery gets a new pending one.
  A room whose delivery was stopped as a broken destination, or abandoned, is re-armed with its attempts reset.
  A room whose delivery is waiting, sending, retrying, sent or stopped by a switch is refused.
  The write is one atomic statement, so a concurrent second request changes nothing.
- The delivery then goes through the drain like any other: governance is asked again, a room still broken is stopped again and stays offered, and a failure advances that room's health alone.
- The delivery records who asked, so a late post reads as made at a leader's request.
- The sender decides what may be caught up: a wrap-up while the outbox still holds it, a reminder only while its session is still scheduled and has not started.
  Nothing is offered once the daily retention pass has removed the content, ninety days after it was written.

## Context

The send-time rule exists so that a room added inside a message's lead time still receives it.
It also means a room that was not ready at the moment of sending never receives that message: a leader who forgot to add the room, or whose webhook had stopped working, had no way to put a sent wrap-up into it afterwards.
The outbox already carries what a late post needs: the frozen facts the email rendered from, a delivery per room with its own status and health, retry, and governance at send time.
The decision is how to reach a single room through that machinery without disturbing anything else.

## Consequences

- A room's post is the same message as the email, rendered from the same frozen facts, with the same retry and governance as any other delivery.
- A room never receives the same message twice, and nobody is mailed again.
- A sender's counts, which are about people, do not change.
- The record answers "why did this arrive late" through the requester, which is personal data and is cleared on erasure like every other user reference in the outbox.
- A deliberate stop by a switch is never overridden by a catch-up.

## Trade-offs

- The outbox gains a second way for a delivery to come into being, so "a delivery was written by the spine" is no longer the only origin, and the requester column is the marker that tells them apart.
- A reminder can no longer be caught up once its session is no longer scheduled ahead, and any message cannot be caught up once the retention pass has removed its content, even where a leader would want it.

## Alternatives considered

- **Re-run the producer for the session.** Rejected: the producer is idempotent on message type and subject by design, so it would do nothing, and forcing it would enqueue the mail again to everyone.
- **Send the post directly, outside the queue, like a test post.** Rejected: there would be no retry, no governance at the moment of sending and no record of the outcome, and a room's health would be unaccounted for.

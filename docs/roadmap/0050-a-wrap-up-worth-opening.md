# Roadmap: A wrap-up worth opening

- **Status:** Shipped
- **Stakeholders:** Member (primary, they receive it) · CoP Leader (secondary, they decide whether it goes and answer for what it says)
- **Theme:** Communication & reach
- **Date:** 2026-08-02

> **Why this exists.** Found by driving the shipped feature end to end after
> [[docs/roadmap/0047-a-voice-for-the-session]] landed.
> Everything below is a defect or a gap in what 0047 built, not a new capability.

## Problem / Opportunity

0047 gave a session a voice.
Reading the mail it actually sends, and watching the page an organizer uses to control it, three things are wrong at once.

**The mail is thinner than the session it describes.**
A held session accumulates resources attached to the session rather than to a segment, and action points captured from the room.
Neither reaches the inbox: the port that feeds the templates is keyed by slot id and silently discards anything without one, and action points have no fact at all.
So the message that exists to tell people what happened omits the two things the session produced.

**The mail does not look like axonia.**
The templates use Tailwind's default neutral palette and promote the `secondary` violet to brand, where the product's brand is pink.
Presenter, topics and body copy carry the same visual weight, so who spoke reads as a footnote.

**The control that decides whether it sends is a filled button for an irreversible action.**
It reports a state and offers that state as a command in the same pixels, it keeps promising a future send about an instant that has passed, and it cannot ever be honest because "Send now" only writes a timestamp that a background sweep acts on up to a minute later.

Behind all of that, the sweep re-derives every message it has already produced, every minute, forever, and does one organization's entire tick inside a single transaction that spans minutes of SMTP.

## Why it matters

The wrap-up is the whole bet of 0047: reaching the people who were not in the room.
A wrap-up that omits what the session produced fails at the only job it has, and one that does not look like the product it comes from spends trust rather than building it.

The organizer half matters for a different reason.
The one destructive action in the feature - mail every member of a community - is currently the most prominent control on the page, with no way to see what will be sent before sending it.

The sweep half is not user-visible today and will be: a single SQL error currently poisons the rest of a drain batch, and a hard kill re-sends a whole batch rather than the single message the spec's "Known limits" documents.

## Sketch

The wrap-up carries everything the session produced, rendered in axonia's own palette with real hierarchy.
Action points become visible on the session that produced them, as a checklist whose tick is the action.
The organizer's control becomes a status card that reads as a fact, with the mutations behind one quiet control and a preview of the actual email before it goes anywhere.
The sweep stops re-deriving settled work, and the drain commits per message rather than per organization.

## Open questions

- Does a member who joins a community today want the wrap-up for a session held before they arrived? Today they get up to 30 days of them. This design says no, which is a behaviour change rather than an optimisation.
- Is "2 could not be reached" information an organizer can act on, or only worry about? The outbox knows it; nothing surfaces it.
- Should a preview be the rendered email itself, or a representation of it? The former is honest and costs a rendering endpoint.

## Success signal

The wrap-up for a session with resources and action points contains them.
An organizer previews before sending at least as often as they send blind.
The sweep's steady-state cost stops scaling with how many sessions are in the window and starts scaling with how many are actually due.

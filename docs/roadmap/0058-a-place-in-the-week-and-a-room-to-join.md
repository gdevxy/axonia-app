# Roadmap: A place in the week, and a room to join

- **Status:** Shipped
- **Stakeholders:** Member (primary, whose week is planned somewhere other than axonia) · CoP Leader (secondary, who maintains the duplicate schedule today)
- **Theme:** Communication & reach (secondary: Meetings & cadence)
- **Date:** 2026-08-15

## Problem / Opportunity

An engineer's week is decided in Outlook or Google Calendar, not in axonia.
A session that exists only in axonia's schedule competes with a calendar that already holds standups, reviews and interviews, and loses: nothing blocks the hour, nothing warns of the conflict, and nothing surfaces at 09:00 on the day.
The member who would have come is the one who never looked.

Underneath that sits a smaller and more concrete gap: **a session has no "where" at all**.
The events model carries a date, a duration, a title, its sections and slots, and a follow-up recording link, but no location and no join link.
Communities that meet remotely, which is most of them, hold their sessions in a Teams or Meet room that axonia has never heard of, so the join link travels by chat message, by calendar invite, or by memory.

The leader closes both gaps by hand.
They keep a parallel recurring invite in the company calendar, carrying the room, alongside axonia's schedule - and the two drift the moment an occurrence is dragged to a new day, because only one of them knows.
This is the same shape [[docs/roadmap/0049-meet-engineers-where-they-already-are]] named for chat: the leader is the integration.

## Why it matters

Two claims of quite different strength, and they should not be blended.

The **defensible** one is the leader's: a duplicate schedule maintained in a second tool, which silently diverges from the real one, is observable work that this removes.
It is also a correctness fix, not just a convenience: today a reschedule in axonia leaves a stale invite standing in everyone's calendar, and the community shows up at the wrong hour.

The **plausible but unmeasured** one is the member's: that a session occupying real time in a real calendar is attended by people who would otherwise have missed it.
It is the same channel-fit bet 0049 made, and like that one it should not promise a lift.
What can be said honestly is that a community whose rhythm is invisible in the tool that decides the week is competing on unfavourable ground.

## Sketch

axonia publishes outward rather than reaching in: no per-member connection, no tenant admin, and it works with Outlook, Google and Apple alike, including at organizations that would never grant a calendar write scope.
A member subscribes to a community's schedule once and its sessions appear in their calendar and stay current on their own, so a reschedule moves the entry that is already there.
A session gains a real **where** - a join link, most likely standing per series since a recurring guild reuses one room - which then travels everywhere the session already does: its page, its reminder, its chat nudge, and now its calendar entry.

Deliberately out of scope for a first pass: axonia holding delegated calendar credentials to write into a member's calendar, and axonia provisioning the Teams or Meet room itself.
Both stay open as later moves; neither is needed for the bet above to pay.

## Open questions

- **Does a subscribed entry claim the hour?** Subscribed calendar feeds typically land as free time, which quietly undoes the whole point. Whether these entries should read as busy, and whether that is even the member's call rather than axonia's, is unresolved.
- **What does the feed publish for a series?** The cadence is deliberately *a hint, not an authoritative recurrence rule*, and future occurrences are virtual and unpersisted. Publishing a real recurrence rule would assert a certainty axonia has chosen not to have; publishing a rolling materialized horizon is honest but reintroduces the wall of ghost sessions 0011 was designed to avoid.
- **Who may hold the URL?** A calendar client cannot authenticate, so a feed address is a bearer secret. What it exposes, whether it is per member or per community, and what happens to it when someone leaves the community or their organization is deprovisioned ([[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]], [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]]) all need answering before it exists.
- **Feed, invite, or both?** A subscription keeps itself current but never registers anyone as attending; an invite attached to the reminder is accepted once and reads as a commitment, but 0051 lets an organizer suppress that reminder entirely, which would silently take the invite with it.
- **Whose clock?** A distributed community is exactly where a calendar earns its keep and exactly where an off-by-one lands. Sessions carry both a `scheduledAt` and an occurrence anchor, and only one of those is an instant.
- **Who owns the room?** Somebody still pastes a join URL. Whether that belongs to the series, the session, or the community, and whether a session may be in-person instead, is unsettled.

## Success signal

Subscriptions that survive: the share of active communities with at least one subscribed member, and whether those subscriptions are still live sixty days later rather than quietly removed as clutter.

Alongside it, the leader-side signal, which is the one worth asking about directly: leaders who report having deleted their parallel recurring invite, and the disappearance of the "we moved it in axonia but the old invite still fired" failure.

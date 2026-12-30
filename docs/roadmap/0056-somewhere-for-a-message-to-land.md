# Roadmap: Somewhere for a message to land

- **Status:** Shipped
- **Stakeholders:** Member (primary) · CoP Leader (secondary, whose messages gain a second place to arrive)
- **Theme:** Communication & reach
- **Date:** 2026-08-13

## Problem / Opportunity

axonia now speaks in two places, and neither of them is axonia.
A reminder goes to an inbox and a wrap-up posts into a chat room, but a member sitting inside the product has no way to see anything that was ever sent to them.
Mail leaves and is gone: the member who deleted the reminder, who reads the product rather than their inbox, or whose own preference held it back, has no record at all and no way to ask what they missed.
[[docs/roadmap/0049-meet-engineers-where-they-already-are]] named this and shipped only the outbound half of it.

Underneath sits a quieter problem with no visible stakeholder.
The outbox keeps every row it has ever written, forever, each with a full frozen copy of the facts its message rendered from, and nothing removes them but the teardown of the whole organization.
That is tolerable while nobody reads the outbox and untenable the moment a member does.

## Why it matters

The firmer half is the preference model, and it is the reason [[docs/roadmap/0049-meet-engineers-where-they-already-are]] argued a second channel was worth having at all.
Today a member's only control is whether a kind of message exists; the engineer drowning in axonia mail can switch it off, and switching it off is indistinguishable from never being told.
A second destination turns that single lever into a choice of *where*, which is the pressure valve a member actually needs: not by mail is a real answer once there is somewhere else for the message to land.

The softer half is the claim that a member reads in-app what they would not read in an inbox.
That is plausible and unmeasured, and the brief should not promise a lift from it.

Retention is not a feature and should not be dressed as one.
It matters because it is what keeps the first half honest: a centre that accumulates into an archive nobody reads has not given a member a record, it has given them a landfill.
Deciding how long a message is kept is the same decision as deciding what the centre is for.

## Sketch

A bell in the top right opens a panel of the member's own messages, newest first, a screenful at a time with more as they scroll, each entry saying which community it came from.
The panel closes on a link to the notification preferences that already exist.
Nothing is deleted by hand: a member marks one read, or marks them all read, and rows age out on their own after a fixed window of 90 days, which is also the thing that stops the outbox growing without bound.

The in-app channel slots into the existing spine beside mail and chat rather than replacing anything, so a message type becomes deliverable by mail, in-app, both, or neither.
Live push is deliberately not part of the bet: a panel that fetches when it is opened is how this pattern usually works, and a persistent connection is a real operational cost for a badge count.

## Open questions

- **Does an in-app entry pass the same governance as mail?** An organization kill switch that stops every outbound message was written about things that leave the product. Whether it also silences something that never leaves is undecided and load-bearing, because the answer decides what an enterprise administrator is actually switching off.
- **Where does the channel choice live?** One choice per message type for the whole account is the simple model; a per-community override is the richer one and the one a member of six communities probably wants. The second is a materially larger bet and should not be assumed into the first.
- **What happens to a member who chooses in-app only and then does not sign in?** The message has been delivered by the product's reckoning and received by nobody. Either that is accepted, or in-app-only needs a floor beneath it, and pretending the question does not exist is how a member misses a session they signed up for.
- **Does the record of what happened outlive the content of the message?** A sender can already read back what became of a message it sent, and an organizer can preview an enqueued one from its frozen facts. Retention makes both go dark after 90 days, so the two either expire together or the record has to be separable from the copy it was rendered from.
- **Is an unopened in-app entry a delivery?** A sender's numbers count people reached, and a member who never opened the panel is a delivery by every mechanical definition and a miss by every useful one.
- **Does a member need to see anything a community sent before they joined it, or anything from a community they have left?** The centre is scoped to a person, but every message in it belongs to something they may no longer be part of.

## Success signal

Opt-out rates fall rather than rise once a second destination exists, and some share of the members who would have switched a message type off choose in-app instead.
That is the sharp reading: a member trading a channel for another channel rather than trading it for silence.
The secondary reading is behavioural, that members arrive on session pages from the panel; and the operational one is simply that the outbox stops growing without bound.

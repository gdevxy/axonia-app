# Roadmap: A voice for the session

- **Status:** Shipped
- **Stakeholders:** Member (primary) · CoP Leader (secondary, the one doing this by hand today)
- **Theme:** Communication & reach (new)
- **Date:** 2026-07-31

## Problem / Opportunity

axonia only speaks when it is spoken to.
Everything it knows - a session open for sign-up next Tuesday, the talk that was given last week, the recording and resources it left behind - sits behind a URL a member has to remember to visit.
Members of a community of practice are peripheral by design and time-starved: they participate in the gaps between sprint commitments, and axonia is not a tab they keep open.
So a session they would have loved passes unnoticed, and the person who could not make Tuesday has no way to learn what happened in that room short of asking a colleague who was there.
The leader compensates by hand, cross-posting a reminder into Slack and typing up a wrap-up out of facts axonia already holds.

## Why it matters

The honest claim is reach, not revenue.
A session's value today is capped at the people who happened to look, and the material a session produces is exactly the asset a community of practice exists to spread beyond the room.
A message that arrives is the cheapest way to turn a passive member into an attendee, and the only way a non-attendee ever learns the session happened at all.
Whether it measurably lifts attendance is unproven and this brief should not promise it: engagement with digest mail is famously poor.
The defensible first bet is narrower - a wrap-up that reaches people who were not there turns sessions that were invisible to them into sessions they know about.
Secondary but real: it retires a recurring chunk of the leader's unpaid coordination work.

## Sketch

Two moments in a session's life become messages: before it happens (this is coming, here is what is on the agenda, sign up) and after it is held (here is what happened, here is the recording and the material).
Both are assembled from what axonia already holds, and both go to the community's members rather than only to the people who signed up - the after-message is aimed squarely at the ones who were not there.
Delivery lands in two places: the member's inbox, and a notification centre inside the app, so a message is never only in an email.
Governing it is the cost of entry rather than a later refinement: a member manages what they receive and can switch any of it off, and a community's owner (or a member they grant the permission to) can opt the whole community out of a class of message or change how far ahead the before-message goes out.

## Open questions

- What would justify generated prose? A held session already carries a follow-up note, a recording link, its slots, presenters, subjects and resources, so a wrap-up can be assembled from facts with no model involved. An LLM would be summarising the organizer's free-text note, or inventing. If prose is generated, who reviews it before it goes out to a customer's members under axonia's name?
- Is a session message transactional or marketing? A member never asked for it, and an enterprise member did not sign up at all, they were provisioned. That distinction drives consent, unsubscribe obligations, and how this squares with the trust surface [[docs/roadmap/0046-the-public-trust-surface]] and erasure [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]].
- Default on or default off? On reaches everyone and risks a customer's first impression of axonia being unwanted mail; off is safe and mostly unused. There is no neutral choice.
- Whose name is in the From line - axonia, the community, or the leader who scheduled the session?
- Does the before-message have a job at all when the cadence is already known and already on the schedule? Its value may be entirely sign-up conversion, in which case it belongs only to sessions that are open for sign-up.
- Volume. A member of six communities gets six of everything. What stops this becoming the thing they mute?
- What happens to a message a member cannot act on because the session is private to a community they only just left, or were removed from between assembly and delivery?

## Success signal

People who were not in the room engage with the session anyway: the wrap-up is opened and its recording or resources are followed by members whose attendance signal was absent.
The counter-signal is as informative as the signal - if opt-out rates climb through the first month, the message is noise and the default, the frequency or the content is wrong.
A secondary, behavioural signal on the leader's side: the manual reminder cross-post stops happening.

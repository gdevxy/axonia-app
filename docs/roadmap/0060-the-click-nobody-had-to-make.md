# Roadmap: The click nobody had to make

- **Status:** Shipped
- **Follows:** [[docs/roadmap/0018-deeper-community-health]]
- **Stakeholders:** CoP Leader (primary, who must say whether the community's output is worth anything) · Leadership / Sponsor (secondary audience for the answer) · Contributor (secondary, via [[docs/roadmap/0017-my-impact-a-place-to-feel-appreciated]])
- **Theme:** Value capture / ROI (secondary: Knowledge sharing & content)
- **Date:** 2026-08-17

## Problem / Opportunity

axonia only sees the acts people perform on purpose.

0018 gave the health panel its reuse signals, and they are good ones: saving an artifact produces **demand**, answering *helped* produces **applied value**, and read together they form an honest `saved → helped` funnel.
Both are deliberate gestures.
A member who needed the RFC six weeks later, found it, opened it, used it and closed the tab has done the single most valuable thing a community library can cause, and the library records nothing at all.
The funnel therefore measures the minority generous enough to save, not the population that benefited.

The same blindness sits on the session.
0058 and 0059 gave a session a place and a join link, so there is now a way in that axonia owns, and nothing counts anyone walking through it.

This is not an oversight, it is an unfinished decision.
0018 asked it in as many words: *"how do you detect reuse cheaply: derive it from artifact views / links-from-elsewhere, or add a lightweight 'this saved me / helped me' gesture?"*
It built the gesture and left the link-follows standing.

## Why it matters

A leader defending a community to a sponsor can currently report how many people were kind enough to bookmark something.
That number is small by construction and reads as small.
The number of times the community's output was actually opened is the one that describes reach, and it is the one nobody has.

Two honesty constraints belong in the claim itself, not in a later correction.

A follow-out is **reach, not applied value**.
It widens the top of the funnel and deepens nothing.
*Helped* remains the only cycle-3 claim the product makes, and this must not be allowed to dress up as one.

And this is a real shift in posture rather than a new dial.
The bookmarks context earns its signal precisely by not surveilling: saving is self-motivated, so the count is honest and nobody was watched.
Counting a follow-out observes people who never opted into being counted.
That is defensible only under the constraint that already governs demand, anonymous and aggregated to the community, never a record of who opened what, and stating that plainly is part of the bet rather than a caveat on it.

## Sketch

The artifact half of this sketch shipped.
The session join-link attendance proxy did not: the design declined it, on the grounds that 0058 publishes the join URL as the calendar entry's conference address, so a large share of members never touch axonia's button, and a number that reads like a headcount and is not one does not belong on a health panel.
Reviving it would be its own item rather than a continuation of this one.

axonia notices when a member leaves by a link it owns, and counts it anonymously.
One mechanism, two readings that must never be added together.

Following an artifact's link out is **reach**: how often the community's captured output was actually opened, sitting above demand in the same funnel and answering the question the funnel currently begs.

Following a session's join link is an **attendance proxy**, and a deliberately weak one.
It undercounts by construction, because 0058 publishes the join URL as the calendar entry's conference address and members join from Teams, from chat, and from the entry itself without ever touching axonia's button.
It is therefore readable as a trend within one community over time, and never as a headcount.
Anything that presents it as "twelve people came" has misread it.

Explicitly out of scope: any per-member record of what was opened, any surface that shows one member what another member looked at, and any attempt to recover real attendance through calendar invites or delegated calendar credentials, which [[docs/roadmap/0058-a-place-in-the-week-and-a-room-to-join]] already declined for good reasons.

## Open questions

- **How is a follow-out actually observed, and what does that cost the link?** Intercepting in the client is cheap and lossy, and blocked by the ad blockers engineers run. Routing through a redirect the product owns is reliable but rewrites every outbound URL, makes an artifact's link depend on axonia being up, and introduces an open-redirect surface that has to be closed. Neither is obviously right and the choice shapes everything downstream.
- **What is a countable follow-out?** One member opening the same recording eleven times in an afternoon is one act of reuse and eleven clicks. Whether counting is deduplicated, over what window, and whether a contributor following their own artifact counts at all, all need answering the way demand already answers the self-save case.
- **Does anonymity survive small communities?** Demand has the same exposure, but reach is a larger number over a smaller population, and a guild of six where one artifact was opened once is close to naming a person. Whether a floor, a coarser bucket, or a suppression threshold is needed is unresolved.
- **Does this reopen 0017?** Reach was that brief's explicitly deferred datapoint. "Your talk's recording was opened forty times" is attributable to the contributor without identifying a single viewer, which makes it the first credible answer to it. Whether that is warm or turns My Impact back into a count to maximise, which 0017 was built to avoid, is a real question and not a foregone yes.
- **Is the join proxy worth having at all?** It may be too lossy to say anything true, and a weak number on a health panel is worse than an absent one. It might belong to a later slice, or nowhere.
- **What does GDPR make of it?** Even aggregated, the counting event is derived from a member's behaviour. How it lands in the personal-data footprint, and what erasure means for a count already aggregated, has to be settled with [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]] rather than after it.

## Success signal

Communities whose reach number is visibly larger than their demand number, which is the whole premise: if the two track each other closely, then saving really was the whole story and this bought nothing.

Alongside it, the leader-side signal worth asking about directly: a leader describing their community's output to a sponsor in terms of how often it got used, rather than how many people bookmarked it.

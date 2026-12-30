# Roadmap: The periodic roundup

- **Status:** Shipped
- **Stakeholders:** Leadership / Sponsor (primary) · Member (secondary, the one who has drifted)
- **Theme:** Value capture / ROI
- **Date:** 2026-07-31

## Problem / Opportunity

The person paying for a community of practice sees nothing between budget reviews.
They fund paid hours out of an engineering budget, and the evidence that the money bought anything is reconstructed from memory by a leader under pressure, once a year, at exactly the moment it is least believable.
axonia now holds the raw material: sessions held, talks given, who presented, what practice was applied, how the community's health is trending.
But it holds all of it behind a page, and a sponsor does not open pages in a tool they do not work in.
The same silence hits from below - a member who has drifted away from a community gets no signal that it is still alive.

## Why it matters

The primer's caveat applies and this brief should respect it: hard-dollar attribution for a community of practice is not defensible, and any roundup claiming to prove ROI would be inventing.
What is defensible is a recurring, factual value **story**.
A month of real activity, arriving unprompted on a predictable rhythm, does not prove the community paid for itself - it makes the community impossible to be invisible at budget time, which is the failure mode that actually kills them.
Twelve roundups in an inbox are a stronger artefact than one retrospective slide, because they were written while the facts were still true.

## Sketch

A recurring roundup, scoped to an organization or a hub, assembled from a period's real activity: sessions held, talks and the people who gave them, first-time contributors, value applied, and what is coming next.
Unlike the per-session messages in [[docs/roadmap/0047-a-voice-for-the-session]], the cadence is driven by the server rather than configured per community, so an account gets one predictable rhythm instead of a matrix of schedules.
The only community-level control is opting out of it.
It rides on whatever delivery and preference machinery 0047 establishes rather than growing its own.

Its governance is the one thing that does not ride on 0047's, and the brief commits to that up front.
A session's messages concern exactly one community, so the right to configure them belongs on that community's policy page, alongside every other delegated management axis.
A roundup concerns *every* community in an organization at once - it is the enterprise-facing half of this idea - so no single community's policy can own it.
The right to configure it is an **organization role permission** from the catalog in [[docs/product/access]], granted through a role on the roles page, the same way managing SSO connections or the directory is.
It applies to organizations of both kinds, enterprise and Community Hub alike.

That permission does not arrive alone, and this item is where it arrives.
The organization-wide kill switch that [[docs/roadmap/0047-a-voice-for-the-session]] shipped has no communication permission of its own today - it rides on the generic right to write to the organization, so anyone who can rename the account can also silence every community's mail.
One permission covers both: configuring the roundup and holding the kill switch are the same authority, exercised over the same thing, at the same scope.
Retrofitting the existing switch onto it is part of this item rather than a separate cleanup, because introducing a second org-level communication permission later is the outcome worth avoiding.

## Open questions

- One roundup, two audiences. A sponsor wants aggregate and trend; a member wants "what did I miss, what is next". A single message serving both usually serves neither. Two variants, or commit to one audience and accept the other is not served?
- Is the sponsor even reachable? The person funding a community may belong to none of them, which makes them invisible to membership-based delivery. If so this is a subscription problem before it is a message problem.
- Weekly or monthly? A small community has no news most weeks, and an empty weekly roundup trains people to ignore it. Monthly may be too slow to feel alive.
- The most honest roundup is the one reporting a quiet month, and it is the least welcome. Does it send anyway? Is a run of thin months a feature, because the leader finally sees the decline, or the thing that gets the roundup muted?
- Naming individuals to leadership. "X presented for the first time" reads as recognition inside the community and as a performance signal when it lands in a manager's inbox. Voluntary participation curdles fast once it is measured upward - see the tension already recorded in [[docs/roadmap/0004-participation-and-recognition]].
- Relationship to [[docs/roadmap/0005-community-health-and-value]], still an Idea. Does the roundup wait for it, or is a roundup the cheaper first delivery of the same intent?
- What is the unit - the organization, or one community? An org-wide roundup for a tenant with fifteen guilds is a newsletter nobody finishes.
- If a community keeps an opt-out, the feature straddles both governance surfaces at once: configured by an organization role permission, escapable by a community policy axis. Is a local escape hatch worth that split, or does an org-wide roundup by definition not admit one?
- The organization's own settings surface is not ready to hold this. The kill switch today is a bare toggle dropped on the general page with no home of its own, and adding roundup configuration beside it makes that worse rather than better. Reworking where an organization's communication governance lives is acknowledged, deliberately deferred to a phase after this one, and should not be allowed to quietly expand this item's scope.
- Does an existing system role pick the new permission up, or does every organization have to grant it deliberately? Seeding it into Owner preserves what an owner can do today; leaving it unseeded means the kill switch stops working for people who hold it right now.

## Success signal

The roundup gets used as evidence: a sponsor or org admin forwards, replies to, or quotes one.
Observable in-product, the leading indicator is traffic back into the health and value views from people who were not otherwise active in the period.
The failing case is equally clear - a roundup that is delivered, never opened, and never referenced is a newsletter, and the honest response is to stop sending it rather than to tune the subject line.

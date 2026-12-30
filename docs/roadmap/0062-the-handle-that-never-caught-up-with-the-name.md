# Roadmap: The handle that never caught up with the name

- **Status:** Idea
- **Stakeholders:** hub Owner (primary) · anyone holding a link to the community (secondary, and the reason this is not trivial)
- **Theme:** Self-serve experience
- **Date:** 2026-08-18

## Problem / Opportunity

A public hub's address is derived from its name at creation and then never moves again.
[[docs/product/hub]] states it plainly: renaming the community carries the registry card, the display name and the look and feel along in the same act, and the address is the one thing that stays behind.

So a community that started as an experiment called *frontend-chat* and grew into the organization's React practice is reachable forever at the name it had on its first afternoon.
A typo made in the creation dialog is permanent.
A community that renamed itself deliberately, which is the ordinary way a Community of Practice discovers what it actually is, now hands out a link that disagrees with its own title.

The Owner's only route out today is deletion and recreation, which ends every membership and all contributed content to fix a string.

## Why it matters

This is a small wart with a disproportionate reach, because the address is the one part of a hub that leaves the product.
It is what gets pasted into a chat channel, a calendar invite, an onboarding page and a README, and it is the first thing a prospective member reads about the community before they can see anything else.

It is a repair, so it is free.

## Sketch

An Owner can choose the community's public address, and change it afterwards.
The uniqueness rule and the refusal-with-a-suggestion behaviour that creation already has apply unchanged.

The interesting part is not choosing it, it is what happens to the old one.

## Open questions

- **Does the previous address die or redirect?**
  Freeing it immediately means every link already in the wild becomes a dead end that discloses nothing, which is the existing behaviour for a deleted hub and is at least consistent.
  Holding it as a redirect keeps those links alive and puts the community into the business of accumulating aliases, and it means a released handle is not really released.
- **Can a released handle be claimed by somebody else, and how soon?**
  [[docs/product/hub]] already treats a deleted hub's address as an unregistered domain, free for anyone.
  A rename makes that far more common, and it opens a squatting shape that deletion did not: rename away from a well-known handle and somebody else can pick it up while the old links still point there.
- **Is there a rate limit?**
  An address that changes weekly is worse than one that never changes, and hub moderation controls of any kind are explicitly not built.
- **What about a private hub?**
  A private hub has no address at all, and changing visibility is likewise not built, so the two questions may need answering together.

## Success signal

An Owner who renames their community and finds the link matches, without anybody having to delete anything.

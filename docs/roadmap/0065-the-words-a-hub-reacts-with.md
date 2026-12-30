# Roadmap: The words a hub reacts with

- **Status:** Shipped
- **Decision:** [[docs/adr/0034-a-reaction-is-not-appreciation]]
- **Stakeholders:** Member (primary, who reacts and who may propose a word) · hub Owner (secondary, who approves what the community says) · CoP Leader (secondary, whose practice ends up with a vocabulary of its own)
- **Theme:** Motivation & participation (secondary: Commercial model / sustainability)
- **Date:** 2026-08-20

> **Shipped 2026-08-21, as a vocabulary a hub owns rather than a set a member carries.**
> Every member of every organization can react with a standard emoji, and with every custom reaction their organization has approved, on the two targets a love already reaches: a talk presented and an artifact captured.
> A live Axonian standing, and equally membership of an enterprise organization, buys the right to **propose** a custom reaction into the hub the member is standing in.
> A proposal is visible to nobody, its proposer included, until a holder of `reaction:write` approves it; that holder's own upload is created approved, because uploading it is already the accountable act.
> Two permissions, `reaction:read` and `reaction:write`, are available to both organization kinds, and organizations that already existed were backfilled onto their seeded Owner role.
> Organizers clear the queue from a **Reactions** tab on `/vocabulary`, beside the vocabularies the product already curates, which also shows how often each approved reaction is used so a removal is an informed one.
> Proposals are rate-limited, and capped per person and per organization.
> Current state: [[docs/product/participation-and-recognition]].
>
> **A reaction is not a love, and never becomes one.**
> It credits nobody, writes no recognised contribution, raises no domain event, reaches neither the health aggregate nor an expertise tier, and never appears on My impact.
> Love remains the only gesture that counts.
> That is a decision rather than an omission, and it is recorded as [[docs/adr/0034-a-reaction-is-not-appreciation]].
>
> **The release condition came off with it.**
> The Axonian's fourth plan line now reads **"Add reactions, in every hub"**, it is true, and the hold on pushing to `main` is released.
> The comment that carried the condition left `axonian-offer.ts` in the same change.

> **The travelling model was replaced, not deferred.**
> This item was written as "Reactions that travel": a member's home vocabulary following them across a hub boundary, with the standing buying the crossing.
> That is Discord's model minus the detail that carries it.
> Discord does not let a paid personal tier mint a glyph; custom emoji are uploaded per server by somebody holding the role for it, and the paid tier buys the right to use them elsewhere.
> Slack and Teams land the same way, and the reason is accountability rather than squeamishness: an administrator who approves a bad image answers to the community that gave them the role, whereas a member who mints one and carries it into four hubs answers to nobody, and every hub they visit inherits a moderation problem it cannot see coming.
> A reaction belongs to the place it is used.
> So the paid capability points the other way: it buys adding a word to the room the member is standing in, published only once somebody accountable approves it.
> Nothing crosses a hub boundary, and "in every hub" describes where the right applies rather than what travels.
> A member of two hubs still cannot use one hub's words in the other, and that is now out of scope rather than parked.

## Problem / Opportunity

axonia had exactly one gesture, and it was deliberately narrow.

Love credits a contributor, feeds the community health aggregate, and moves an expertise tier.
There was no way for a member to say *this made me laugh*, *this is the thing everyone kept getting wrong*, or *ship it*, because every one of those would have had to be counted as appreciation to be said at all.
A practice that cannot say those things in its own words is missing the part of a community that is not measurable.

There was also a sentence in the product that people relied on.
Since 2026-08-19 the Axonian's plan card, on the public pricing page and on the page where a member enters a card, listed a reactions capability that did not exist.
That copy went in on one stated condition: nothing carrying it reaches `main`, and therefore production, until the capability behind it is real.
The condition was held by a human, a comment at the definition site, and this file, because no build step can tell that a sentence is not yet true.

## Why it matters

A hub's reaction vocabulary is the most community-shaped thing it owns.
It is what a practice sounds like when it is pleased, and it is different in every room.
Giving a community the words it reacts with is a stronger claim on belonging than any counter, and it is the half of motivation that the recognition work deliberately left alone.

It also keeps the carve-out rule in its strictest form.
Reacting is free, for every member of every organization, and the approved set is free to use in full.
What the standing buys is the right to add to that set, which is a contribution visible to the whole hub rather than a decoration visible to its holder.
A member who never pays holds strictly more after this shipped than before it, when there were no reactions at all.

## Success signal

A hub whose picker opens on a group of words nobody else has, and a member who reaches for one of them without thinking about where it came from.

The failure that matters is a reaction quietly becoming a second currency: a count that ranks a contribution, a badge for reacting, a tier that moves.
Each of those reverses [[docs/adr/0034-a-reaction-is-not-appreciation]] rather than extending it.

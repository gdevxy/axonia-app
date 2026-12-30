# Roadmap: Shareable community invites

- **Status:** Shipped
- **Stakeholders:** CoP Leader (Owner/Organizer of a self-serve community) · Member (the
  sharer, and the invited newcomer)
- **Theme:** Go-to-market
- **Date:** 2026-07-08

> Follows directly from [[docs/roadmap/0021-self-serve-social-signup-and-community-hubs]],
> which shipped *discovery* (public communities only) but not *sharing*. The hub context
> already defines private visibility as "hidden, **invite-only**" — this item builds the
> invite mechanism that definition promises.

## Problem / Opportunity

A private self-serve community is currently a dead end: it is invisible to non-members and
has no invite mechanism, so nobody but its creator can ever join it. The Owner who chose
"private" at creation picked an option the product doesn't actually honour yet — their
community literally cannot grow. Public communities fare better (shareable address, anonymous
preview, one-click join) but offer no explicit *share* affordance, so word-of-mouth spread
relies on members copying the URL from the address bar.

## Why it matters

Sharing is the missing half of the Discord/Slack-shaped growth model 0021 bet on: most people
*join*, and they join because someone *brought them*. Discover only catches strangers browsing
a gallery; invites let every existing member act as a growth channel, and they unlock the
private-community offering that is currently shipped but unusable. The value is a leading
indicator — invited joins per community — not a hard business outcome.

## Sketch

A Slack/Discord-style **invite link** for self-serve communities: whoever holds the capability
generates a link, shares it anywhere, and the recipient clicks it, signs in if needed, sees the
community's card, and accepts to become a Member in one act — the same one-step join that
Discover uses today, just reached through an invite instead of the gallery. Links are
revocable and can expire. Who may create and share invites is a **policy axis** in the
community's existing delegation model: organizer-only by default, openable to all members as
trust grows. Scope is **hubs only** — enterprise organizations stay SSO/SCIM-governed, and
their communities are already self-join within the org.

## Open questions

- **The sanctioned reveal:** a private community is supposed to be indistinguishable from one
  that doesn't exist — what exactly may an invite link show pre-accept (name? member count?
  mark?), and does a revoked/expired link fall back to "doesn't exist"?
- **Link lifecycle defaults:** expiry and use-limit semantics — one evergreen link per
  community (Slack-ish), or many individually revocable links with optional expiry/max-uses
  (Discord-ish)?
- **Public communities too?** They're joinable without an invite — does the same share
  affordance simply copy the public address there, and does an invite link add anything
  (e.g. attribution of who brought whom)?
- **Abuse:** invite links are a spam vector once communities have content — does this pull
  the deferred moderation question (rate limits, revoke-all) closer?

## Success signal

An Owner creates a private community, sends one link to five colleagues, and all five are
inside minutes later with no admin involved — and private community creation stops being a
trap. Observable as invited joins appearing alongside discover-joins, especially for private
communities, whose member counts today can never exceed one.

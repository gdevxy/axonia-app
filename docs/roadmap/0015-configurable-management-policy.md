# Roadmap: Configurable management policy

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** CoP operations
- **Date:** 2026-06-29
- **Origin:** Extends [[docs/roadmap/0010-configurable-contribution-policy]] — that
  item made *who may contribute* configurable; this applies the same per-community
  stance to *who may manage*, the half of community governance still hard-coded to
  organizers-only.

## Problem / Opportunity

The shipped Contribution policy let a community open its *contribution* actions to
members. But every *management* action stays all-or-nothing: the burger menu (Edit
identity, Look & feel, Members & roles, Contribution policy, Archive) renders only
for organizers, and the underlying guard is a hard organizer check. So a Leader who
trusts members to help run the community has only one lever — promote them to full
`ORGANIZER`, handing over everything at once, including the dangerous bits. There is
no way to say "members may manage the look & feel" without also letting them archive
the community. The opportunity is a **per-community management policy** that moves
the management gate section by section, the same way the contribution policy already
moves the contribution gate.

## Why it matters

Management is the invisible labor that burns Leaders out and concentrates bus-factor
on one person. Letting a community distribute it — opening the lighter, safer
sections to members while keeping the destructive ones curated — eases that load and
lets mature, member-run communities actually self-manage. The sections differ
sharply in blast radius (changing the look & feel vs. archiving the community or
re-assigning roles), which is exactly why a single "members can manage" toggle would
be too blunt and per-section granularity is the point. This is a reduced-Leader-load
and resilience play, not a hard-dollar outcome — the honest claim is lower organizer
burden and a higher bus-factor, not measurable revenue.

## Sketch

A per-community management policy, organizer-managed, that mirrors the Contribution
policy page: one toggle per burger-menu section, each flipping *organizers-only ↔
all members*. The burger menu and the management authorization guard read the policy
instead of applying a hard organizer check, so the same surfaces appear and act per
the community's chosen stance. New communities default to fully curated, consistent
with the contribution policy default. Shape only — the section list, where the policy
record lives, and which sections (if any) stay permanently organizer-only are for the
later design pass.

## Open questions

- Does the "open to all members" stance fit management as well as it fit
  contribution? Archiving or re-assigning roles by *any* member is far higher
  blast-radius than queuing a topic — should the riskiest sections (Archive,
  Members & roles) be excluded from the policy, or do they need per-person
  delegation rather than an all-members stance?
- One policy or two? Extend the existing contribution-policy record (it is the same
  governance-stance pattern) or stand up a sibling management policy alongside it.
- How does this interact with the **last-organizer invariant**? If members can
  manage roles, the rule that a community always keeps at least one organizer must
  still hold.
- Visibility: today the whole burger menu is organizer-gated. With a per-section
  policy, each item's render and enablement becomes policy-driven — what does a
  member see for a section that's still curated?
- Default for a brand-new community — fully curated (organizers-only on every
  section), matching the contribution policy default?

## Success signal

Communities actually open some management sections to members and run with
management distributed rather than bottlenecked on a single organizer — without the
last-organizer invariant being violated or a rise in accidental destructive actions
(e.g. unwanted archives). The management bus-factor of an active community is no
longer one.

# Roadmap: Delegable curation & community health

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** CoP operations
- **Date:** 2026-07-01
- **Origin:** Extends [[docs/roadmap/0015-configurable-management-policy]] — that item
  made the community's own management sections delegable; this brings the two remaining
  organizer-only *Manage* capabilities, which live in neighbouring contexts, under the
  same per-community stance.

## Problem / Opportunity

The management policy let a community open its management sections to members, but two
capabilities under the community's *Manage* area stayed hard-coded to organizers: curating
the **expertise taxonomy** (merging/splitting look-alike tags) and viewing **community
health**. Both were gated by a bare organizer check, so a Leader who trusted a member to
tend the tag vocabulary, or to keep an eye on the community's vital signs, again had only
the blunt lever of full promotion. The opportunity was to fold these two into the existing
management policy so they move section by section like every other governance switch.

## Why it matters

Tag curation is ongoing gardening and health-watching is stewardship — exactly the kind of
recurring labor a healthy, mature community should be able to distribute off the single
organizer. Delegating them lowers Leader load and raises bus-factor, without handing a
member the destructive powers (archive, role changes) that full promotion would.

## Outcome

Two axes were added to the management policy — `canCurateTags` and `canViewHealth` — each
defaulting to organizers-only and flippable to all-members. Their delegation lives in the
**community** context (which owns the policy), while enforcement stays in the **expertise**
and **health** contexts, each reading the axis through a port — mirroring how the events
context consumes the contribution policy. On the policy page the thin *People* group became
**People & knowledge**, gathering members, curation, and health as the community's human
dimension. The community *Manage* navigation became fully policy-driven: a member granted
one capability sees exactly that entry and no other.

See [[docs/product/communities-and-membership]], [[docs/product/expertise]], and
[[docs/product/community-health-and-value]] for the current state.

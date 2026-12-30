# Roadmap: Kind-aware Roles page for self-serve hubs

- **Status:** Shipped
- **Stakeholders:** CoP Leader (hub owner / creator)
- **Theme:** Self-serve experience
- **Date:** 2026-07-09

## Problem / Opportunity

A self-serve Community Hub owner who opens the Roles page is shown the full
enterprise permission catalog - including whole groups that mean nothing in a hub.
The admin *nav* is already curated by org kind (a hub's rail lists only Users,
Roles, Community types, Library types, Section types, never Login methods or
Directory sync), but the permission *matrix inside the Roles page* is not: it
renders the flat 19-permission catalog with its **Single sign-on** and **Directory
sync** groups intact. A hub logs in via Google/GitHub and has no SSO connection and
no SCIM provisioning, so these toggles gate capabilities that don't exist - the
pages they'd point at aren't even routed for a hub. The seeded hub Owner also
literally *holds* those dead permissions, so they show as granted. **Community
types** is similar: a hub's community is implicitly always a CoP, so that group is
noise too. The result is a governance screen that presents an individual
practitioner with enterprise-IT knobs, quietly undercutting the self-serve promise
of "no admin, no SSO, no engineer in the loop."

## Why it matters

This is about product coherence and trust for the individual-practitioner
audience, not a hard business metric. A self-serve owner should feel the product
was built for them, not an enterprise console with a few things hidden. Every
control that can't do anything is a small credibility tax and a source of "wait,
do I need to configure SSO?" confusion. The payoff is a leading indicator - a
cleaner, more legible first governance experience - not measurable revenue.

## Sketch

Give the permission catalog the same kind-awareness the nav already has: when the
active org is `kind: HUB`, suppress the permission groups that map to no hub
capability - `sso:*`, `scim:*`, and `community_kind:*` - while keeping
`library_type:*`, `section_type:*`, `member:*`, `role:*`, `organization:*`, and
`community:create`. High-level only; the design pass decides whether this is
purely a display filter over `PERMISSION_GROUPS`/`RoleList` or should also change
what the hub Owner role is *seeded* with, so it never carries permissions it can't
exercise.

## Open questions

- **Display-only vs seeding.** Hide the enterprise groups in the UI, or also stop
  seeding hub Owner with `sso:*`/`scim:*`/`community_kind:*` so the model itself is
  honest? (The latter is cleaner but touches the backend seed and any effective-
  permission reads.)
- **Custom roles in a hub.** Author-a-custom-role should presumably offer the same
  reduced set; confirm a hub-authored custom role can't reference a suppressed
  permission.
- **Where "hub-irrelevant" is defined.** Today the enterprise-only set is implied
  in three places (nav curation, routing, seeding). Should there be one source of
  truth for "which permissions apply to which org kind" rather than a filter list
  that can drift?
- **Related bug, not solved here.** A hub's enterprise-admin deep-link (e.g.
  `/admin/login-methods`) redirects to `/communities/:id/admin/login-methods`,
  which has no nested route and renders a **blank page**. Worth a routing catch-all
  or redirect, tracked alongside this but separable.

## Success signal

A hub owner opening the Roles page sees only permissions that correspond to a real
capability in their hub - no SSO, Directory sync, or Community types toggles - and
no seeded role appears to hold a permission that gates a screen the hub doesn't
have.

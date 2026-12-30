# Roadmap: Enterprise foundation

- **Status:** Shipped
- **Stakeholders:** Leadership / Sponsor (primary), CoP Leader (secondary)
- **Theme:** Enterprise / platform
- **Date:** 2026-05-31

> **Progress (2026-06-20):** the enterprise foundation is largely shipped — real
> authentication and user profiles ([[docs/product/identity]]), the RBAC engine and
> admin console ([[docs/product/access]]), **self-service SSO federation**, **database-enforced
> multi-tenant isolation** (Postgres row-level security), **SCIM 2.0
> provisioning/de-provisioning** (Okta/Entra; Users + Groups; per-org hashed token;
> reconciliation on login; access read-side unlocks for provenance, assignee counts, and
> a user's groups), and **organizations as an operating boundary** (org membership,
> user-facing org switcher, enterable-orgs computation, active-org validation,
> community org-scoping, admin CRUD). The final slice — **org-unit
> (team/department/BU) mapping** with the `teamOf` seam — has now landed too
> ([[docs/product/identity]]): each person's org-unit is synced from the corporate
> directory and exposed for [[docs/roadmap/0005-community-health-and-value]]'s cross-team
> reach to consume. The epic is complete.

## Problem / Opportunity

For an organization to adopt axonia at all, it has to fit enterprise reality: one
tenant per company with data isolation, employees signing in with corporate
identity (SSO/SAML), provisioning and deprovisioning handled automatically
(SCIM), and communities mapping onto the org's real structure. Without this,
a company's security review cannot accept axonia, no matter how good the
product is.

## Why it matters

These are the conditions a company sets before its people may use axonia at all.
They produce little end-user delight on their own, which is why they are sequenced
last in this roadmap.
The value is the removal of adoption blockers, not a user-facing feature.

## Sketch

Multi-tenant isolation, SSO/SAML login, SCIM-style provisioning, and mapping
communities to org units (team/department/BU). Foundational platform work that
a company's IT and security teams require before they agree.

## Remaining slice — org-unit mapping (`teamOf`)

The last unshipped piece. It exists to serve **one** signal in
[[docs/roadmap/0005-community-health-and-value]]: *cross-team reach* — does a community
draw from many org-units or just one. Decisions taken (2026-06-24):

- **Not a role.** Authorization (`access`) answers *what you may do*; an org-unit answers
  *where you sit*. They have different cardinality (a handful of roles vs. hundreds of
  units), different owners (admin-granted vs. directory-synced), and different shape (flat
  permission bundle vs. a hierarchy). Modelling "Team: Payments" as a permission-less role
  would be a category error. Org-unit is an attribute of identity, not a grant.
- **Auto-populated from the directory — no new admin toil.** It rides the SCIM sync already
  live. Enterprise IdPs already push the SCIM **enterprise user extension**
  (`...:extension:enterprise:2.0:User`): `department`, `division`, `organization`, and a
  `manager` reference. Today's sync *discards* these; the slice is largely "stop dropping
  fields we already receive" — capture them on the directory record and, from the `manager`
  chain, materialize the unit tree. This is the same data DX-style tools ride on; it is not
  magic, just standard SCIM fields plus the manager chain.
- **A nullable `teamOf(person) → OrgUnit?` port.** How it resolves is an adapter choice, and
  absence is first-class:
  - **Enterprise (SSO + SCIM):** resolves off the synced directory.
  - **Self-serve (individuals starting their own communities):** **no unit** — `teamOf`
    returns null. Decided: we do **not** add a self-declared team field on spec; it would be
    low-trust and mostly empty.
- **0005 degrades gracefully.** Cross-team reach is the *only* health signal needing
  `teamOf`; the load-bearing ones (bus factor, contribution concentration, cadence,
  retention) need no org-unit. When `teamOf` is null the view simply hides that one dial —
  no fork in the domain.

## Open questions

- How early does the first real company actually force this, and could it pull
  forward ahead of the later product epics?
- Which identity providers do we support first?
- ~~How much org-structure mapping is genuinely needed vs. gold-plating?~~ Settled (see
  *Remaining slice* above): read the SCIM enterprise extension + manager chain in enterprise
  mode; null in self-serve. No self-declared fallback.
- Multi-tenancy model (shared vs. isolated) is a heavy architectural call — how
  much to commit now vs. design-for-later?
- Does community-to-org mapping belong here or in epic 0001?

## Success signal

A company onboards via its own identity provider, employees sign in with corporate
credentials, and it passes a basic security review without custom one-off work.

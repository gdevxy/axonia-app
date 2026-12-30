# Roadmap: Self-serve social sign-up & Community Hubs

- **Status:** Shipped
- **Stakeholders:** Self (owner) · Individual practitioners (new primary audience) · Leadership / Sponsor (funnel)
- **Theme:** Go-to-market
- **Date:** 2026-07-03

> **Sequencing (2026-07-03):** this epic **precedes** the marketing landing page
> ([[docs/roadmap/0020-marketing-landing-page]]). A "global product page" only works if a
> stranger who lands on it can *act* — sign up and start a community. Self-serve social
> sign-up is what turns the landing page from a brochure into a front door, and it settles the
> landing page's CTA: *"Start free with Google/GitHub."*

## Problem / Opportunity

axonia is hard-wired enterprise-only: every user must belong to an Organization (the `org`
claim is required, fail-closed), membership is admin/SCIM-provisioned, and access is granted by
an admin. A random individual cannot sign up and use the product at all — they authenticate,
then hit a 401 (no org) and, past that, zero permissions. That closes the door on the entire
self-serve / individual-practitioner audience and on any organic, bottom-up adoption.

The opportunity is to open axonia to individuals **without abandoning the enterprise model** —
by opening up the multi-org machinery that already exists (one person ↔ many orgs, a switcher,
per-org RLS isolation) to self-serve creation and joining.

## The model (Discord/Slack-shaped)

- Logging in with **Google or GitHub** gives you an *identity*, not automatically an org.
- You can **create** one or more **Community Hubs** on demand (a Hub is an Organization with
  `kind: HUB` — same entity, same RLS, friendlier label). Creator becomes its Owner.
- A Hub is **public** (discoverable, instant self-join) or **private** (invite-only).
- You **discover and join** public hubs freely; most people join, a few create.
- **Enterprise orgs are unchanged** — just `kind: ENTERPRISE`, always private, SSO/SCIM-governed.
- Crucial invariant: **public means "anyone may join," not "anyone may read."** You still join
  (get the `org` claim) to see any content, so RLS stays fail-closed and untouched.

## Why it matters

This is the growth unlock: it lets the product be adopted one practitioner at a time, gives the
landing page a real conversion, and creates shareable public hub URLs (`axonia.dev/h/<slug>`)
that spread on their own. It reuses — rather than fights — the cross-organization identity and
per-org isolation already shipped in [[docs/roadmap/0006-enterprise-foundation]].

## Sketch / decomposition

- **A — Social login + org-agnostic auth.** Google/GitHub identity providers in Keycloak; a
  first-login that does *not* force org membership; a small set of org-agnostic endpoints (the
  pattern `GET /me/organizations` already uses) backing a logged-in-but-no-hub **home**.
- **B — Hub lifecycle.** Self-serve create (creator = Owner), `kind` + `visibility` on the
  Organization, the create-a-hub modal.
- **C — Discovery + join.** A public-hub directory read model (public metadata only), the
  Discover gallery, a shareable public hub **preview** page, instant self-join, and a
  reintroduced baseline **Member** role for joiners.

## Open questions

- **Moderation:** v1 is fully open (any user creates public hubs). At what scale does spam/junk
  force a creation rate-limit or a review step? (Flagged, not built.)
- **Token re-scope:** create/join both end in a silent OIDC re-scope — the same mechanism as
  org-switching, which a backend note flags as *"the remaining live-KC spike."* Is it live yet?
  It's a shared prerequisite.
- **Personal-vs-enterprise graduation:** someone signs up personally, then their employer rolls
  out an enterprise org — do they just end up with two orgs and switch, or is there a migration
  story? (Deferred; two-orgs-and-switch is the default.)

## Success signal

A stranger signs in with Google, lands on a home that invites them to create or discover, joins
a public Community Hub in one or two clicks, and starts participating — all with no admin, no
SSO, and no engineer in the loop, while enterprise tenants and cross-org isolation keep working
exactly as before.

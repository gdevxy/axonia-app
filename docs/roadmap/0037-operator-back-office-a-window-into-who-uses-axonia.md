# Roadmap: Operator back-office - a window into who uses axonia

- **Status:** Superseded
- **Stakeholders:** axonia operator / support team (internal, vendor-side - a persona the CoP triangle does not cover)
- **Theme:** Vendor operations / back-office (a new theme: internal tooling for axonia's own staff, distinct from the customer-facing themes)
- **Date:** 2026-07-23

> **Superseded (2026-12-30)**, because axonia online has no back office any more.
> See [[docs/adr/0067-axonia-online-has-no-back-office]].

> **Shipped v1 (read window + UI provisioning), 2026-07-23.** Code-complete and verified end
> to end locally, production rollout pending per the checklist in `backoffice/README.md`; teardown and
> impersonation spun off to
> [[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]] and
> [[docs/roadmap/0039-operator-impersonation-sign-in-as-a-customer-admin]].

## Problem / Opportunity

Today an axonia operator has no window into their own product.
Provisioning an enterprise Organization is a GitHub Actions workflow run by hand.
Answering "who is using the platform right now" - how many customers, which communities, how many members, what state an account is in - means reading the production database directly.
There is no single place that gives an overall picture of the customer base, let alone one that helps a support person understand a specific account without SQL.
As the number of live customers grows past the handful an operator can hold in their head, that gap turns every support question and every provisioning run into a bespoke, error-prone task.

## Why it matters

This is operational leverage for axonia-the-company, not a customer-facing capability.
The honest value is a leading indicator, not a hard business metric: an operator who can see the whole customer base at a glance, and answer "what's going on with account X" in seconds, makes fewer mistakes and gives faster support than one piecing it together from GitHub logs and database rows.
It also removes a real safety hazard.
Routine operator work currently requires production database access, and the product docs already flag that a hand-edited delete would silently orphan rows across roughly forty tables.
A read-first back-office replaces "log into prod and poke around" with a purpose-built, least-privilege surface.

## Sketch

A small, separate app in the monorepo (its own codebase, alongside `backend/` and `frontend/`), for axonia staff only - no customer ever touches it.
Its spine is a shallow, overview-first read model: a list of customers / Organizations with headline counts (communities, members, kind, health at a glance), drilling one level into a single account's communities and SSO/SCIM state.
Breadth over depth - an operator's sense of the whole platform, not deep analytics.
Around that spine sit the two operator actions that today live outside the product: provisioning an Organization (and `resend-invite`), promoted from the GitHub workflow into a guard-railed UI action, and enough support diagnostics to unblock a stuck sign-in.
It stays deliberately thin: a console for understanding, plus a few safe actions, not a second product.

## Open questions

- Does provisioning actually move here, or does the back-office stay read-only and keep launching the existing GitHub workflow? Owning the write path is more valuable but pulls in auth, audit, and the "born complete or not at all" provisioning invariant.
- Deprovisioning: the product has no delete path by design (a hand delete orphans rows across ~40 tables). Does a back-office finally own a safe teardown, or must it refuse to, like everything else does today?
- How does an operator authenticate, and how is this walled off from customer data and RLS? A vendor-side view crosses every Organization boundary the product exists to enforce, so it needs its own deliberate isolation answer rather than reusing customer auth.
- Separate codebase vs. an admin slice of the existing frontend: the idea leans toward a separate app - is the isolation worth a third deployable in the monorepo?
- What is the real first-day scope of "support"? Reading SSO/SCIM state is cheap; anything that mutates a customer's configuration is a much larger commitment.

## Success signal

An operator can answer "how many customers do we have, and what is the state of account X" from one screen, without opening the database or a GitHub Actions log.
And the next enterprise onboarding is run from this app rather than from a workflow file.

## Follow-ups

Recorded here, verbatim from the design spec, as what v1 deliberately leaves open:

- ~~Retire the static ops token and `.github/workflows/provision-enterprise.yml` once UI provisioning is proven in production.~~ Done 2026-08-30: UI provisioning is proven in production, the workflow is deleted and the static token is gone. The `operators` realm is now the only way onto `/ops`.
- The viewer / operator role split, expected to become necessary when 0038 (teardown) or 0039 (impersonation) lands.
- Companion roadmap items 0038 and 0039 build on the seams left here: the audit log, the `operators` realm, the privileged datasource, the inert `lifecycleState` and "Sign in as admin" affordances.

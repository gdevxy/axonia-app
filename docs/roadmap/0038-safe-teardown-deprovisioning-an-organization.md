# Roadmap: Close of Organization - safe teardown / deprovisioning

- **Status:** Shipped
- **Stakeholders:** axonia operator / support team (internal, vendor-side)
- **Theme:** Vendor operations / back-office
- **Date:** 2026-07-23

> **Since 2026-12-30** the back office that offered Close is gone. A closed Organization stays closed.
> See [[docs/adr/0067-axonia-online-has-no-back-office]].

> **Shipped 2026-07-25.** Irreversible Close of a suspended enterprise Organization, shipped
> from the back-office; suspend/unsuspend (the minimal lifecycle core folded in from 0040)
> shipped alongside it.

## Problem / Opportunity

The product has no delete path for an enterprise Organization, by design.
Nothing foreign-keys `organization`, so a hand-delete neither cascades nor fails: it orphans rows across roughly forty tables while Postgres reports success.
The onboarding runbook therefore tells customers the slug is permanent.
That is a real gap rather than a stance: a customer who churns, or a slug created in error, has no clean exit, and the operator has no safe way to retire either.

## Why it matters

This closes the one lifecycle operation the platform cannot currently perform at all.
A back-office that can provision but never retire leaves every mistake and every departed customer permanent, which quietly grows the database into a graveyard and keeps stale Organizations issuing tokens.

## Scope

This item is the **irreversible close of an enterprise Organization**: the genuine hard teardown, and nothing else.
It is an operator-only act, performed by axonia through the back-office; no customer can trigger it.

Two adjacent capabilities were split out so this one stays focused on the dangerous, invariant-heavy cascade:

- The reversible **soft-disable** (suspend / archive) is its own item, [[docs/roadmap/0040-soft-disable-suspend-or-archive-an-organization]].
  It flips the lifecycle state without destroying anything, and is the everyday tool teardown is not.
  It is a **prerequisite**: teardown may only run against an already-suspended Organization, never a live one, so 0040 introduces the `active → suspended` lifecycle that 0038 extends with the terminal `→ closed`.
- The member-level **GDPR right to be forgotten** (export and erase one person) is its own item, [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]].
  Org teardown satisfies erasure in bulk when a whole customer leaves; individual erasure is finer-grained and lives there.

## Sketch

Spun off from [[docs/roadmap/0037-operator-back-office-a-window-into-who-uses-axonia]], which reserves the seams for it: a computed `lifecycleState` column already rendered in the roster and drill-down, and the append-only audit log to write to.
A genuine hard teardown: an explicit, ordered cascade across the roughly forty tables plus the Keycloak Organization and its native users, run under the Organization's own RLS scope so the delete can see and is limited to exactly those rows, behind a hard irreversibility confirmation and a full audit of what was removed.
Because it destroys every member's personal data along with the Organization, it also serves as the bulk-erasure answer to GDPR when an entire customer departs.

## Open questions

- Cascade ordering and RLS during a delete: the cascade must run with a scope that can actually see the rows, in an order that respects references the schema does not declare.
- Keycloak users who belong to more than one Organization must survive the teardown of one of them.
- Export or backup before an irreversible delete, and an irreversibility guard strong enough that teardown cannot be a mis-click.

## Success signal

An operator can retire a customer from the back-office, reversibly (suspend) or permanently (teardown), with no orphaned rows left behind and a complete audit record of what was removed.

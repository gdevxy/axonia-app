# ADR-0032: A person is an isolation scope

- **Status:** Accepted
- **Date:** 2026-08-19
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

The product has a second isolation axis.
Alongside the Postgres GUC `app.current_org`, every connection now also carries **`app.current_subject`**, set on open from the authenticated principal and reset on close, by the same `OrganizationAwareDataSource` that has always done it for the Organization.
A row rooted at a person is isolated by that GUC and carries no `organization_id` at all.

The axis is strictly additive.
Every existing policy is untouched, and a connection carrying no subject sees no person-rooted rows, failing closed in the same direction the organization axis already fails.

Four rules come with it, and none of them is optional.

**`SubjectScope.runAs` MUST wrap the `@Transactional` entry point.**
It is the sibling of `OrganizationScope.runAs` and carries the identical hard rule for the identical reason: the GUC is chosen when the transaction acquires its connection, so a scope entered after that point is silently ignored and every statement matches zero rows.
Background work with no request and no JWT names its subject through `SubjectAuthentication`, which grants no authorities and exists only to be read by the resolver.

**A permissive `FOR SELECT` policy is allowed only on a table holding nothing but a subject and non-commercial facts.**
`standing` has one, because "does this person hold a standing" has to answer for the forty people rendering an attendee list, and the row holds a subject, a ring name and two dates - which discloses nothing a community roster does not already show.
`standing_charge` and `standing_card` have none: what somebody paid, and the card they paid it with, are subject-scoped for reads as well as writes.
One table could not honour both questions, which is why there are three.

**Any person-scoped policy needs a test that connects as `axonia_app`.**
Testcontainers connects as the database owner, and an owner bypasses RLS by ownership, so a broken person-scoped policy passes green and fails in production.
`StandingRlsStackIsolationTest` is the recipe, migrating as the superuser and connecting the application datasource as the least-privilege runtime role, exactly as `RlsStackIsolationTest` already does on the organization axis.

**Work that must read across subjects does not use this axis at all.**
It goes through the tenant-discovery pattern instead, described below.

## Context

There was exactly one isolation axis in the product before this.
`app.current_org` is set on connection open and every table's policy is keyed on `organization_id`, down to and including `identity_user`, which holds one row per person per Organization.

A person who belongs to no Organization therefore had **zero rows in the database**.
Their identity existed only in Keycloak and `/me` was served from the sign-in identity.
A purchase made by a person was the first thing axonia ever stored about such a person, and its payer is a person rather than a tenant, so there was no Organization to scope their rows to and no honest way to invent one.

The alternatives were both worse.
Scoping a person's row to whichever hub they happened to be in when they bought would make the standing die with that hub, which is the opposite of what a standing that travels means.
Leaving the rows unscoped and filtering in the application would put the product's only person-rooted commercial record behind a `WHERE` clause rather than behind the database, one forgotten predicate away from a stranger reading somebody's charges.

### Two things the design did not anticipate

Both were discovered during implementation and both are load-bearing.

**A background sweep that must read across subjects cannot use the subject-scoped path at all.**
The renewal tick asks the provider about every charge that is not yet terminal, across every person, before any one person's scope exists to read it.
`axonia_app` carries no `app.current_subject` at that point, so the subject-isolation policy fails closed for it and the query returns zero rows every time - a silent no-op in production, green in every test, because `jdbc:tc` connects as the table owner.
That is the exact failure this axis's RLS discipline exists to catch, and it was caught only because a real `axonia_app` connection was probed rather than the green suite trusted.

The answer is the tenant-discovery pattern already used on the organization axis, one axis over: a **column-level grant** to `axonia_communication_read` plus a permissive policy for that role alone, and a narrow repository on the discovery pool.
`V65` and `OpenStandingCharges` are the person-axis instance, and the fourth caller of a primitive `V30`, `V45`, `V48` and `V54` already established.
Routing through the existing role rather than minting a second cross-tenant hole is what keeps [[docs/adr/0027-background-work-runs-per-organization]]'s single privileged-read primitive intact.

The grant being **column-level** is a trap with teeth.
Postgres checks column privileges for every column a statement references, the `WHERE` clause included, so a filter added later needs its own `GRANT` and a missing one fails only in production, where it aborts the whole tick.
`StandingRlsStackIsolationTest.theDiscoveryRoleSeesOpenChargesAcrossEverybody` goes red if a column is dropped from `V65`'s grant, which is the first thing in this repository ever to catch that.

**Anonymising a row in place under RLS requires more than an UPDATE policy.**
Two separate rules block the one write an erasure has to perform, and only the first is obvious.
A `FOR ALL` subject-isolation policy's `WITH CHECK` demands that the row coming out still names the person in force, and an erasure surrogate never can.
Postgres additionally requires the updated row to remain **visible** under the table's SELECT policies afterwards, so even a permissive `FOR UPDATE` policy of its own is not enough: the anonymised row must be readable by somebody, or the write aborts with "new row violates row-level security policy" regardless.

`V66` buys exactly that one write and nothing more, with a transaction-local `app.erasure_surrogate` GUC the eraser declares before the UPDATE.
The write may only start from a row the person in force owns, may only produce the value the caller declared up front, and that value must itself be shaped like an erasure surrogate - so the mechanism can only ever be used to forget, never to reattribute.
With no surrogate declared, `current_setting` returns NULL and both predicates are simply false, so nothing about anybody's charges becomes readable.

## Consequences

- **A person is now a first-class scope, and the database enforces it.**
  Two people's charges are isolated by a policy rather than by a query, and `StandingRlsStackIsolationTest` proves it against the role production actually runs as.
- **`SubjectScope` gives background work a way in.**
  A tick or an erasure with no request and no JWT can act inside one person's scope, which is what makes person-rooted scheduled work possible at all.
  It is also the second place in the product where the wrap-the-transaction rule has to be honoured by hand, and the rule is stated on both classes.
- **Erasure gains a second axis.**
  A `MemberDataEraser` runs inside `OrganizationScope.runAs`, where no subject is in force, so it can never touch a person-rooted table.
  `PersonDataEraser` exists for that reason; see [[docs/adr/0033-a-person-may-be-a-billing-subject]].
- **The permissive-read rule is what keeps the batch read honest.**
  Because it is a rule about the table's contents rather than about convenience, a future person-rooted table cannot acquire a permissive read simply because a list page would find one useful.
  Adding a commercial column to `standing` would make its existing policy wrong, which is the point.
- **Background work is no longer only per Organization.**
  [[docs/adr/0027-background-work-runs-per-organization]] describes a second scheduling shape now: the standing's tick runs per person, over `standing` rows rather than over the Organization registry.
  That departure is recorded on the tick itself.
- **A cross-subject read is a deliberate, narrow, tested act.**
  It cannot be reached from the ordinary repository at all, which is exactly the property that turned a silent production no-op into something a test can hold.

## Trade-offs

- **Two GUCs mean two ways to forget one.**
  The wrap-the-transaction trap has already been fallen into once on the organization axis, and this doubles the surface for it.
  What mitigates it is that the failure is always the same shape - zero rows, silently - and that the only reliable detector is an `axonia_app` test rather than a code review.
- **The gates cannot see a missing column grant.**
  `jdbc:tc` connects as superuser, so nothing in an ordinary test run notices, and only a hand-written test against the discovery role does.
  There is one such test today and no mechanism forcing a future cross-subject read to acquire one.
- **`V66` is a third GUC, and a bespoke one.**
  It exists to buy a single write on a single table, and its narrowness is what makes it acceptable rather than a general escape hatch.
  A second table needing an in-place anonymisation under person-scoped RLS would need the same reasoning done again rather than reusing a general mechanism, which is deliberate: a general one would be a read hole.
- **A permissive read is a judgement call every time.**
  The rule is precise about what disqualifies a table, but somebody still has to apply it, and the cost of getting it wrong is disclosure rather than a failing build.

# Roadmap: Who is in this account - an operator drill-down into its people

- **Status:** Superseded
- **Stakeholders:** axonia operator / support team (internal, vendor-side); the Member as data subject, whose personal data is what appears on screen
- **Theme:** Vendor operations / back-office
- **Date:** 2026-07-25

> **Superseded (2026-12-30)**, because axonia online has no back office any more.
> See [[docs/adr/0067-axonia-online-has-no-back-office]].

> **Shipped 2026-07-26.** The people list (filters, sort, paging, facet counts) and the person
> detail (roles, communities, directory groups, live sign-on facts and diagnosis, degrading
> when the identity provider is unreachable) shipped from the back-office.

## Problem / Opportunity

The back-office window stops at counts.
An operator can read that a customer has 214 members, 180 of them directory-synced, and nothing at all about who those people are.
So every people-shaped support question falls back to the production database: "Alice cannot sign in", "Bob says he is not in the Platform Guild", "who at this customer can actually change settings".
That is precisely the fallback [[docs/roadmap/0037-operator-back-office-a-window-into-who-uses-axonia]] set out to eliminate, and it eliminated it for accounts but not for people.
The gap also blocks the two pending vendor items outright, because both must name one individual: 0039's reserved "Sign in as admin" affordance has no way to choose a target, and 0041's erasure and export are scoped to a single member.

## Why it matters

It finishes the job the window started.
Today the honest statement is "an operator rarely needs production SQL"; with a people level it becomes "an operator never does" for support work, which is a safety property and not just a convenience.
The value is a leading indicator, not a business outcome: faster answers on people-shaped tickets and one less reason to hold production database access.
The leverage beyond its own screen is real though, since it is the shared prerequisite for both [[docs/roadmap/0039-operator-impersonation-sign-in-as-a-customer-admin]] and [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]], each of which currently has no way to point at a person.

## Sketch

The third level of the window: roster of accounts, then one account, then the people in it.
The list itself reads local records only, so it stays fast and filterable: one search box matching across name and email, plus narrowing by role, by how the person arrived (directory-synced versus provisioned on first sign-in), and by account state (never signed in, active, dormant).
Selecting one person opens their own view, and only there does the back-office reach live to the identity provider for that individual's real sign-on state - a deliberate and narrow break from the window's local-only rule, placed exactly where the support value sits.
That per-person view is also where the reserved seams finally land: it is the natural home for "Sign in as admin" once impersonation ships, and for a member-level export or erasure after it.
Scoped strictly inside one account - there is no cross-Organization people search, which would be a far more sensitive surface and its own decision.

## Open questions

- Reading personal data is itself an act worth recording, but the audit log today captures operator writes only. Does opening a named person's page become an audit event, and if not, what is the answer to a customer's DPO?
- Data minimisation: how much of a person is defensible to show. Name, email, role, and account state have a clear operational purpose; anything past that needs to justify itself.
- What "role" means as a filter, given the roles a Community Hub exposes differ from an enterprise Organization's (see [[docs/roadmap/0027-kind-aware-roles-page-for-hubs]]) - it may not be one vocabulary across both kinds.
- Whether community membership is a filter or just a fact on the person's page.
- "Dormant" needs a definition, and it is not yet clear the window has a per-person last-activity signal to derive it from.
- Whether a Community Hub's people list means the same thing as an enterprise Organization's, given hub members arrive by self-serve sign-up rather than by provisioning.
- What a closed Organization shows here: the tombstone rule removes every card that would describe erased data, which presumably takes this one with it.
- Whether the deferred viewer / operator role split should finally land with this item, since this is the first back-office screen that puts named individuals' personal data on a page.

## Success signal

An operator can answer "is this specific person set up correctly at this customer, and why can they not sign in" from the back-office alone, without opening the production database.
And when impersonation ships, the operator picks the target from this list rather than from a SQL query.

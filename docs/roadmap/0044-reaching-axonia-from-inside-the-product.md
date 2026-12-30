# Roadmap: Reaching axonia from inside the product

- **Status:** Shipped
- **Stakeholders:** Member (primary) · CoP Leader (secondary, the one who feels responsible when the tool fails their community) · axonia itself, as the vendor receiving the reports
- **Theme:** Support & feedback loop (new)
- **Date:** 2026-07-29

## Problem / Opportunity

A member who hits a wall in axonia has nowhere to go.
There is no contact affordance anywhere in the signed-in app: nothing in the account menu, nothing in `/docs`, no "something is broken here" on any page.
The channels that exist are ones the vendor knows about and the customer has never been shown.
So a broken feature ends in a shrug and quiet disengagement, and a good idea from the person best placed to have it never reaches us.
The rare report that does arrive by email lands stripped of everything triage needs: which organization, which role, which page, which browser, which version.

## Why it matters

The honest value is not revenue, it is that the feedback loop does not currently exist.
Two concrete gains.
First, intake quality: a form can attach the organization, role, route and app version that axonia already knows, turning a vague "it's broken" into something actionable without an email round trip.
Second, near-zero handling cost: the Zapier pipe into labelled GitHub issues is already built, so a submitted report becomes tracked work with no human in the middle.
The retention argument (silence when the product fails erodes trust in a young product) is plausible but unmeasured, and this brief should not lean on it.

## Sketch

One "get help" affordance reachable from anywhere signed in, offering three routes.
Plain email to `support@axonia.dev` stays in the member's own mail client, which needs nothing built.
The two Zapier-backed routes are in-product forms: report something broken, and suggest something.
The broken form asks how badly it blocks the reporter, and that severity travels into the GitHub issue alongside the context axonia attaches for them.
On submit the reporter gets a reference they can quote in a later email, so a conversation can be tied back to the report.
Where the affordance lives, and whether it also appears on error and empty states, is design work for later.

## Open questions

- Do customer-submitted reports land in a **public** GitHub repository? Their prose can name their own people, internal systems and clients. This must be squared with ADR-0017 (personal data footprint is a hard gate) and the erasure guarantees [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]] just shipped. Load-bearing: it may constrain the form copy, the attached context, or the destination itself.
- Does the reporter see the context being attached before sending, or is it silent? This is a trust decision, not a technical one.
- The reference is issued by axonia at submit, but the issue is created downstream by Zapier. What happens when that hop fails? A reference pointing at nothing is worse than no reference.
- Who can reach the forms? Every member invites volume but catches the person who actually saw the bug; restricting to leads and admins loses them. And the failure most in need of a channel is the one that keeps someone out of the product entirely, which no signed-in surface can serve.
- A report submitted from an impersonated session ([[docs/roadmap/0039-operator-impersonation-sign-in-as-a-customer-admin]]) must be attributed to the operator, not the customer.
- Do two categories hold, or does everything arrive as "broken" because that is the box with the urgency field?

## Success signal

Reports actually arrive.
A channel that stays empty for a month after launch is the finding, not a success.
Beyond volume, the signal is the share of incoming reports triageable without an email round trip asking which organization, which page, which browser, and whether traffic that used to arrive as undirected mail to `support@` starts arriving pre-classified.

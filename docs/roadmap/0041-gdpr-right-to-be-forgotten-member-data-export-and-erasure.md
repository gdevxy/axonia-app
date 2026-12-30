# Roadmap: GDPR right to be forgotten - member data export and erasure

- **Status:** Shipped
- **Stakeholders:** the Member (data subject); CoP Leader / Leadership as controllers; axonia operator as processor
- **Theme:** Compliance / identity
- **Date:** 2026-07-24

> **Shipped 2026-07-28.** A self-serve member can export or erase their own data from the
> profile menu, an enterprise administrator can export a whole Organization behind a new
> permission, and a departed member (deactivated or erased) is excluded from suggestion
> surfaces while their history survives anonymised. See [[docs/product/privacy]] and
> [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]].

## Problem / Opportunity

axonia holds personal data about every member of every Organization: their identity, their contributions, their expertise signals, their attendance, their recognition.
Under GDPR a data subject has the right to obtain a copy of that data (portability, Article 20 / access, Article 15) and the right to have it erased (right to be forgotten, Article 17).
The platform can do neither today.
There is no way to export one person's data, and no way to erase one person while leaving the Organization they belonged to intact.
This is a compliance gap, not a nice-to-have: an enterprise customer's DPA will expect both operations to exist before they trust us with their engineers' data.

## Why it matters

Erasure and export are legal obligations with deadlines, not features we can defer indefinitely.
The org-level counterpart, wiping an entire Organization, is covered by [[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]] and satisfies erasure in bulk when a whole customer leaves.
But the individual right is finer-grained and more common: one engineer leaves one community and asks to be forgotten, while the Organization and everyone else in it stays live.
That is the case this item exists to serve.

## Sketch

Two related member-level operations, distinct from org teardown but sharing its hard problem of reaching personal data spread across roughly forty tables.

- **Export.** Assemble everything the platform holds about one member into a portable, human-readable package: their profile, contributions, love given and received, expertise, attendance, bookmarks, tokens.
- **Erasure.** Remove or irreversibly anonymise that same personal data while preserving the integrity of what must remain (aggregate counts, others' contributions that merely reference the departed member), and remove the person from the identity provider unless they belong to another Organization.

Both are scoped to a single `identity_user` within a single Organization, run under that Organization's RLS scope, and audited.
Who may trigger them, the member themselves, their CoP Leader, or only an operator, is an open question that decides where the surface lives.

## Open questions

- Erase versus anonymise: which data is deleted outright and which is anonymised so that aggregate history (a session's attendance count, a topic's vote total) survives without naming the person.
- Who initiates: a self-service member action, a CoP-Leader action, or an operator-only back-office action like teardown; this decides whether the surface is customer-facing or vendor-side.
- The identity-provider half: removing a member from the Keycloak Organization, and the same multi-Organization survival rule teardown faces (a person in two Organizations is only erased from the one).
- How export is delivered and secured, given it is a package of one person's personal data.
- Interaction with directory sync: erasing a member whom SCIM will simply re-provision on the next sync is not erasure at all.

## Success signal

A member's personal data can be exported on request and erased on request, within one Organization, in a way that satisfies a GDPR data-subject request without destroying the Organization or the legitimate aggregate history around them.

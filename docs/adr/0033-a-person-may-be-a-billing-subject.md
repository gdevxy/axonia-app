# ADR-0033: A person may be a billing subject, and the money outlives them anonymously

- **Status:** Superseded by ADR-0066
- **Date:** 2026-08-19
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

A person, and not only an Organization, could be the one who pays.

- The rows about that person lived in a module of their own, `dev.axonia.standing`, so `dev.axonia.billing` kept holding no personal data.
- Closing an Organization never deleted them, because what a person bought did not belong to the Organization they were in.
- Erasing the person anonymised them: the amount and the date stayed, the name and every value derived from it went.

## Context

`MemberDataEraser` runs once per Organization, inside `OrganizationScope`, where no person is in force.
It matches no row of a table scoped to a person, and it never runs for a person who belongs to no Organization.
`PersonDataEraser` was added for that reason: it runs once per person, inside `SubjectScope`.

## Consequences

- **Erasure has two axes, and they are not interchangeable.** A table rooted at a person uses the person axis; choosing the other one fails silently.
- An erased person leaves no receipt on the person axis, because a receipt would keep the identifier that was just removed.
- A value derived from a person's identifier is personal data too, and is anonymised with it.

ADR-0066 removed the payments. Both erasure axes stay, and `dev.axonia.retired` erases the rows that are left.

# ADR-0061: A name is read only through a pattern an Organization declares

- **Status:** Accepted
- **Date:** 2026-11-17
- **Scope:** Repository-wide (the `identity` bounded context, and every context that names or greets a member)
- **Amends:** the rule in [[docs/product/identity]] that a display name is never decomposed
- **References:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]] · [[docs/adr/0041-communication-asks-for-a-recipient-directory-rather-than-importing-one.md]]

## Decision

A display name is still never decomposed by guesswork.
It is read into a given name and a family name only through a **name pattern** that the member's Organization has declared, and a name that no pattern matches is kept whole.

**An Organization declares an ordered list of name patterns.**
A pattern is literal text with exactly one `{given}` and one `{family}`, such as `{family}, {given}-NORTHWIND`.
It must match the whole received name, ignoring case, and the first matching pattern wins.
An empty list is the default and leaves every name exactly as received.

**Identity stores three facts and keeps the first untouched.**
The **received name** is the name as the provider or SCIM asserted it, and it is the source of truth.
The **display name** is `{given} {family}` when a pattern matched, otherwise it equals the received name.
The **given name** is the captured `{given}` when a pattern matched, otherwise it is absent.
Identity's existing API keeps its shape, so every surface that shows a name shows the display name with no change of its own.

**Greetings use the given name and fall back to the whole name.**
A surface that addresses a person uses the given name when it exists and the display name otherwise.
No surface guesses a first name from the first word of a name.

**SCIM sees only the received name.**
A SCIM read returns the received name as `displayName`, so the directory never sees the tidied name as drift.

**Provider-structured names are ignored.**
SCIM `name.givenName`, `name.familyName` and the OIDC `given_name` claim are deliberately not read.
The declared pattern is the only source of a given name.

**Saving the list recomputes the Organization at once.**
Every member of the Organization is recomputed in the same transaction, so the setting takes effect immediately and removing a pattern restores the received names.
Lists keep sorting by the display name, so they read in given-name order once a pattern applies, and no family name is stored.

**All three names are personal data under ADR-0017.**
They are exported, erased and purged together with the existing display name.

## Context

A company directory can assert names in a house format such as `Rochat, Aurélia-NORTHWIND`.
The product showed that string verbatim, and its greetings took the first word of it, which produced `Rochat,`.
That guess already broke the identity rule that a name is never decomposed, and the clutter cost room in narrow surfaces such as the notification panel.

The rule exists because a name has no universal structure, and inventing one mangles the names that do not fit.
That risk is carried by the guess, not by the parts.
An Organization knows how its own directory writes names, so a format it declares is a statement of fact about that directory and not a guess by the product.

## Alternatives considered

- **Infer the format automatically.** Rejected: it is the guess the rule forbids, and a wrong inference rewrites real names.
- **Use the provider's structured name parts.** Rejected: many providers send none, and those that do disagree with the company's house format.
- **A preset order plus a suffix to drop.** Rejected: it covers only the orders listed in advance.
- **A regular expression.** Rejected: most Organization admins cannot write one, and a mistake silently matches nobody.
- **Return the tidied name over SCIM.** Rejected: the directory would see drift and patch every user on each cycle.

## Consequences

- A name that matches no pattern is never half-parsed or altered.
- A guest who signed in with a social provider is unaffected unless a pattern matches their whole name.
- A pattern that is too loose can read a given name wrongly, so the settings page previews the effect on real members before saving.
- Names already frozen into sent messages, outbox facts and invite snapshots are not rewritten.
- The tidied name always has the form `{given} {family}`, and the output format is not configurable.

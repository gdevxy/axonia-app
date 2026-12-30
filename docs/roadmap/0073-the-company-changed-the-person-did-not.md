# Roadmap: The company changed, the person did not

- **Status:** Shipped
- **Stakeholders:** Member (primary, they lose everything they built); Customer IT admin (secondary, they run the cutover and field the complaints); CoP Leader (secondary, their community's roster and contribution record fragments under them)
- **Theme:** Enterprise / platform (identity)
- **Date:** 2026-09-04
- **Origin:** Surfaced while reading back [[docs/roadmap/0035-route-every-email-domain-a-connection-declares]].
  Its sibling, the same symptom caused by axonia's own plumbing rather than by a real change of
  identity, is a defect and is tracked separately in
  [[docs/roadmap/0074-the-rename-that-made-a-stranger]].

## Problem / Opportunity

Companies merge, get acquired, and replace their identity provider.
When that happens the members of a customer's communities sign in one Monday and are strangers:
every contribution, every talk they gave, every piece of expertise the graph learned about them,
their standing and their impact page, all of it stays attached to an account nobody can reach any
more.
Axonia has no way to know they are the same people, because they genuinely are not the same
identities: a new identity provider issues new subjects and carries none of the old one's
identifiers.
Nothing in the product, on either the customer's side or axonia's, can currently say otherwise.
A corporate event outside anyone's control silently resets the one thing the customer has been
paying to accumulate.

## Why it matters

This is a continuity and trust problem, not a measurable revenue one, and it is worth being honest
about which.
The defensible claim is that the accumulated record is most of what makes axonia worth renewing:
a community's history, and a member's visible standing inside it, are exactly the assets a fresh
tenant does not have.
Losing them at a merger destroys that value at the single worst moment, when the customer is
consolidating vendors and every contract is being looked at again.
The second-order cost is on the CoP Leader, who inherits a roster that has quietly doubled and a
health picture that reads as a collapse in participation that never happened.

## Sketch

The direction chosen at framing is that the **customer's IT admin declares a rule, not a list**.
Rather than mapping people one by one, the admin states once that people arriving through the new
connection are the same people who used to arrive through the old one, and on what basis they
should be matched.
Axonia applies that rule as each member actually arrives, so a company of two thousand costs one
decision rather than two thousand rows, and a person the rule does not match is simply new rather
than wrongly merged.
An explicit per-person mapping stays available as the escape hatch for whoever the rule misses,
but it is the exception, not the mechanism.

## Open questions

- What can the rule match on when the address changed too, which in a rebrand-plus-merger it
  usually has? A rule keyed on email address covers the common case and misses exactly the people
  a merger renames.
- Is a wrong match recoverable? Merging two different humans in the same organization moves one
  person's personal data onto another's account, which is a privacy incident rather than a bug,
  and the item should decide up front whether the operation is reversible or must instead be
  unable to guess.
- Who never comes back? Some fraction of the old accounts will never be claimed. Do they linger,
  count toward the roster and the health signals, get erased on the customer's schedule, or become
  the identity team's problem under [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]].
- Does the rule run at cutover or on arrival? Applying it as each person signs in spreads the risk
  and needs no downtime, but leaves the roster visibly half-migrated for as long as the tail takes.
- Is this the same act as replacing a connection, or a separate one? A customer might change
  identity provider without any merger at all, and the two should probably not need different
  ceremonies.
- Does the CoP Leader need to see it happening? A roster that reshapes itself under a Leader with
  no explanation is its own problem, separate from whether the matching was correct.
- Should the member ever be asked to confirm? Rejected as the primary mechanism because a wrong
  guess leaks one member's identity to another, but it may still be the right fallback for the
  people the rule cannot match.

## Success signal

A customer replaces their identity provider, their admin makes one declaration, and members sign
in through the new provider to find their contributions, expertise, standing and impact exactly
where they left them.
The CoP Leader's roster does not double, and community health shows no participation cliff on the
week of the cutover.
Where axonia cannot match somebody it says so, rather than quietly creating a second person.

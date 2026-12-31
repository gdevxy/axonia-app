# ADR-0070: An account belongs to whoever holds a way in

- **Status:** Accepted
- **Date:** 2026-12-31
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

An account belongs to the person as soon as it has a way in of their own: Google, GitHub or a password they have set themselves.
It belongs to a company only when that company's connection or directory is its one way in.

- The ways in that the account has today decide, never the one used for this session and never how the person first arrived.
- Only the identity provider knows them, so they are read from it when the question comes up, and no copy is kept.
- A person who owns their account keeps it at every sign-in, also when a company is their only membership.
- They can export what a company holds about them, and erase their account, as in a community.
- A company **vouches** for somebody when one of its connections or its directory knows them. While it does, it answers for its part: it refuses that export, and it refuses the erasure of the whole account and is named in the refusal. Once the membership ends, erasure works. For erasure, being deprovisioned by the directory counts as its end too.
- When the ways in cannot be read, nothing is erased and nothing is guessed.
- The export of a whole company stays with its Owner, beside the rights of its members.

The open core asks its questions through one neutral port, and the Self-hosted edition keeps its answer: the installation owns every account.

## Context

Two rules used to hang on the kind of the Organization.
Members of an enterprise could not export or erase their own data, and somebody whose only memberships were enterprises had their platform account erased at sign-in.
Both were right while every enterprise was provisioned with its own login, because then the employer had created every account in it.

Companies that anybody can open break that assumption.
A person who follows a colleague's link with their own Google account would have lost the account and the right to erase it, without being told, by accepting an invitation.
The kind of the Organization cannot tell this person from an employee who exists only in the company's directory. How each of them signs in can.

## Consequences

- Connecting a company login never takes an account from somebody who already had their own way in.
- The last direct Owner of a company cannot erase their account, as they cannot leave it.
- Two people in the same company can hold different rights, and the Privacy page follows the person rather than the Organization.
- An employee whose only way in is the company login sees no change while they are a member.
- A company that still vouches for somebody at the moment they erase their account keeps the rows it holds about them, also after their membership has ended. One that does not vouch keeps nothing that names them.
- Sign-in, the Privacy page, export and erasure depend on the identity provider answering. No ordinary request does.

## Trade-offs

- Somebody with their own way in, whom a company also vouches for, has to end that membership before they can erase. The alternative, erasing around the company, would let one person remove records the company answers for.
- Linking Google to an account that a company created makes it the person's. That is intended: from then on they can sign in without the company.
- Reading live costs a remote call at each of these moments. A stored copy would be faster, and wrong from the day somebody links or removes a login.

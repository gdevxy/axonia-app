# ADR-0071: What a company's login says counts only in that company

- **Status:** Accepted
- **Date:** 2026-12-31
- **Scope:** Repository-wide (`backend/`, `backend/keycloak/`, `selfhosted-edge/`)
- **References:** [[docs/adr/0038-axonia-ships-a-keycloak-server-extension.md]], [[docs/adr/0056-email-domain-routing-lives-on-the-keycloak-organization.md]], [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in.md]]

## Decision

A company's connection and its directory speak for that company, and for no other part of an account.

**Addresses**

- An address a connection asserts is stored on the account only when its domain is proven for the connection's Organization.
- Otherwise the person signs in all the same, without an address, and the first sign-in after the proof stores it.
- An address from Google or GitHub is stored only when the provider states that it is verified.
- An account that has an address keeps it.

**Links**

- An account is linked to a login only by signing in through that login. Nothing links on request, for any provider.
- Where another account holds the address, the person confirms that account at the first sign-in, or keeps an account of their own.

**Groups**

- A group is stored with the connection that asserted it, and counts only in the Organization that connection belongs to.
- A group without a connection counts nowhere in the Cloud.
- The open core asks one neutral port which groups count. The Self-hosted edition has one company, so its answer is the claim as it is.

**Domains**

- The claims, proofs and routes in axonia's database decide which domains an Organization holds at Keycloak.
- Keycloak is told after the change is committed. What it did not take stays marked as due, and a sweep repeats it.
- The sweep works in both directions: a domain without a proof is unbound, and a proven domain with a route is bound.
- A write to a connection still reaches Keycloak before its commit, because its outcome decides whether the connection exists. If it is not committed, the same marks settle its domains and the providers it created. Changed settings of an existing connection are settled by the next save.
- Settling removes a provider only after such an incomplete write, and only one that write could have created.
- A domain without a claim in axonia is an operator's. It is logged and left alone.

**Switch-off**

- Whoever a company's directory switches off is refused in that company, from their next request, in both editions and also when they had never signed in.
- The rest of the account is untouched, and switching the person on again restores what they had.
- The directory does not lift a removal made by an Owner.

## Context

A company opens its own Organization and connects its own login server, so the server's administrator decides what it asserts.
The account behind it is shared: one person has one account across the Cloud, whatever they belong to.
So everything on that account needs an answer to who stated it, and for whom it counts.

A proven domain is the one fact that ties a company to an address, and the product already asks for it before it routes anybody.

## Consequences

- A company can connect its login before its domain is proven. Its people work without an address until then, and receive no mail.
- One person can belong to two companies that both use a group called `admins`, and holds in each only what that company says.
- An access token carries the groups of every connection its person used, so the backend and the self-hosted edge accept 48 KB of request headers. That is two connections with 200 groups each.
- The rules on addresses, links and groups run inside Keycloak, in the server extension. The Keycloak image is deployed before the backend.
- An account that is kept apart from another one with the same address leaves a warning in Keycloak's log and counts in `axonia.keycloak.accounts.kept.apart`, without personal data.
- A new account from Google or GitHub is named after the provider and the person's id there. Existing usernames stay.

## Trade-offs

- **Refusing the sign-in at an unproven domain** would be simpler to explain. It would also lock a company out of trying its login before its DNS is ready, which is when administrators try it.
- **Comparing the token's identity provider with the Organization** would need no tag on a group. After a sign-in elsewhere, refreshing an older session would read groups another connection wrote since, so the source is stored with each group instead.
- **Reading groups from the synced directory only** would take them away from every company that connects a login without directory sync.
- **No linking on request** means that somebody who wants to add a login to their account signs out and arrives through it. One way to link is one place to get right.
- **Telling Keycloak after the commit** leaves a short time in which it still holds the earlier state. Telling it before would leave Keycloak ahead of the database whenever a commit fails, with nothing to notice it.
- **Google and GitHub without a verified address** give an account without one. The address is filled in at a later sign-in, once the provider states it as verified.

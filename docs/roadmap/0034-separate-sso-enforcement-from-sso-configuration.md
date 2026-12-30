# Roadmap: Separate SSO enforcement from SSO configuration

- **Status:** Superseded
- **Stakeholders:** Customer IT admin (primary, they are the one who gets locked out); Leadership / Sponsor (a locked-out customer on day one is an escalation with no self-service remedy); DevOps (recovery today requires axonia staff in the Keycloak admin console)
- **Theme:** Enterprise integration (identity)
- **Date:** 2026-07-20

> **Superseded (2026-07-22)** by the move to SCIM-only provisioning behind an
> Axonia-managed Entra tenant. With no native passwords, the bootstrap administrator has
> no password path to remove, so enabling a connection can no longer lock the only repair
> account out, and the enforcement-versus-configuration split this item proposes is moot.
> Nothing here was built; the problem was dissolved by the design change, recorded in
> [[docs/adr/0014-enterprise-identity-configured-in-customer-tenant]].

> **Why this exists.** Surfaced during the live Entra tenant walk (2026-07-20).
> The walk asked a simple question: the bootstrap administrator's account is native, with a
> password, and their email address sits inside the domain the customer is about to federate.
> What happens the next time they sign in?
> Answering it exposed a design property nobody had chosen deliberately.

## Problem / Opportunity

axonia has no notion of enforcement.
A connection is either absent or live, and the moment it is live, domain routing applies.

`kc.org.broker.redirect.mode.email-matches` sends any address in the connection's domain
straight to the customer's identity provider, before any password prompt.
The bootstrap administrator's username **is** an address in that domain.
So creating a connection silently removes the only password path into the only account that
can repair a broken connection.

The failure mode is circular: the customer's identity provider breaks, the administrator cannot
sign in to fix it, and the account that exists precisely to fix it is behind the thing that is
broken.
Recovery requires axonia staff in the Keycloak admin console, which is not self-service and does
not scale past a handful of customers.

This is not hypothetical.
Eight defects found during the walk on 2026-07-20 each produced a login that failed *after* the
redirect had already started.
Had enforcement been live for a real customer during any of them, their administrator would have
been locked out by an axonia bug, with no way back in.

## What the market does

Researched 2026-07-20 against current public documentation for Okta, Auth0, GitHub, Vercel,
Slack, Notion, Datadog and Confluent.

**Configuration and enforcement are separate states, near-universally.**
GitHub gates the transition hard: its "Test SAML configuration" step *"must be successful before
you can save the SAML settings"*.
Vercel gates it by session state: enforcement can only be armed by an owner who is *"currently
authenticated with SAML SSO"*, explicitly so that *"your configuration is working properly before
tightening access"* - and **editing the configuration automatically disarms enforcement**.
Slack and Notion carry explicit required-vs-optional settings.

Datadog and Confluent are the weakest examples, and notably they are the two that enforce by
*subtraction*: you enforce by disabling other login methods, and neither documents a
test-before-enforce step.

**Every product retains at least one recovery path, and no two solve it the same way.**
Owner password bypass (Slack, Notion), a per-user exemption flag (Datadog, documented verbatim
as being for emergencies), single-use recovery codes granting 24 hours (GitHub, which has no
owner exemption), a documented local admin account (Confluent instructs customers to keep one),
and a bypass URL that skips routing (Okta's `/login/default`).
Zero recovery paths is not a variant anyone ships.

**Nobody blocks enforcement that would leave zero reachable administrators.**
All seven only warn.
Datadog comes closest with a structural rule that at least one login *method* stay enabled, which
is not the same as one reachable *human*.

## Rough shape

Adopt Vercel's model, which needs no new account concept and no credential storage:

1. **Enforcement becomes a second, explicit setting**, separate from the existence of a
   connection. A connection that exists but is not enforced offers the identity provider as an
   option without removing the password path.
2. **Enforcement can only be armed by an administrator whose current session was established
   through that connection.** A broken connection therefore cannot reach the enforced state, which
   is what makes lockout-by-our-own-bug structurally impossible.
3. **Editing a connection auto-disarms enforcement**, forcing re-proof before access tightens
   again.
4. **Refuse to arm enforcement that would leave zero reachable administrators**, rather than
   warning. This is the one point where the market only advises, and where axonia can be
   straightforwardly better.

Domain routing (`kc.org.broker.redirect.mode.email-matches`) becomes a consequence of enforcement
rather than of connection creation.

## Open questions

- Does Keycloak's organization routing support "offer this identity provider but still accept a
  password", or does an unenforced connection require leaving the per-tenant button on the login
  page - which leaks the customer list on a shared login page, the very thing the walk objected to?
- How is "my current session came through this connection" determined at the moment of arming?
  The identity provider alias is on the brokered session; confirm it is readable server-side.
- If Keycloak cannot express unenforced-but-configured cleanly, is the fallback a bypass route in
  the spirit of Okta's `/login/default`, and how is that route protected from becoming a
  general-purpose way around a customer's security policy?
- Does the bootstrap administrator remain the designated recovery identity indefinitely, or should
  a customer be able to nominate a different one once real administrators exist?
- Related, and deliberately out of scope here: account linking on first federated login. The
  bootstrap administrator already has a native account, so their first federated sign-in hits
  Keycloak's built-in linking flow. Auth0's guidance is explicit that linking must never happen on
  an email claim alone. Tracked separately.

## Success signal

A customer IT admin connects their identity provider, signs in through it to prove it works, and
only then requires it for everyone.
If their identity provider later breaks, they can still get in and fix it themselves, without
contacting axonia.
An administrator cannot reach a state where nobody can sign in.

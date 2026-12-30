# ADR-0051: The Self-hosted edition signs in against the company's own identity provider, with no broker

- **Status:** Accepted
- **Date:** 2026-09-26
- **Scope:** Repository-wide (the Self-hosted edition of [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]]: `backend/`, `edge/`, `frontend/`)
- **Roadmap:** [[docs/roadmap/0102-a-copy-that-never-leaves-the-building]]
- **References:** [[docs/adr/0011-organization-as-the-single-tenancy-boundary]] · [[docs/adr/0012-enterprise-organizations-are-provisioned]] · [[docs/adr/0013-group-bindings-authored-by-value-directory-enumeration-optional]] · [[docs/adr/0014-enterprise-identity-configured-in-customer-tenant]] · [[docs/adr/0036-the-edge-is-the-oauth-client]] · [[docs/adr/0047-axonia-is-the-mcp-authorization-server]]

## Decision

**The Self-hosted edition trusts exactly one OpenID Connect issuer, the company's own, and runs no identity broker.**
There is no Keycloak in the Self-hosted edition.
The company registers axonia as a confidential client in its identity provider, Microsoft Entra ID being the first target, and gives the deployment the issuer URL, the client credentials and the audience.

**The edge stays the OAuth client.**
The Self-hosted edition's Node edge runs the same `edge/src/auth.ts` as the Cloudflare Worker, so ADR-0036 holds unchanged: the edge performs the code exchange, seals the refresh token into an `HttpOnly` cookie, and the browser holds only a short-lived access token in memory.
The module finds the authorize, token and end-session endpoints through the issuer's discovery document rather than assuming Keycloak's paths.

**The backend validates issuer and audience, then normalises the token into axonia's own claim shape.**
Accepting a token from a corporate issuer without checking its audience would accept a token minted for any other application in the same directory, so the audience check is mandatory in the Self-hosted edition and the deployment refuses to start without one.
A single converter then maps the provider's token into the claims every downstream reader already uses:

| axonia claim | Self-hosted edition source | Default |
| --- | --- | --- |
| `org` | The deployment's one Organization id, from configuration | none, required |
| `sub` | A configurable claim | `sub`; `oid` is recommended for Entra |
| `groups` | A configurable claim | `groups` |
| `email`, `name` | Configurable claims | `email`, falling back to `preferred_username`; `name` |

`CurrentToken`, the `OrganizationResolver`, row-level security, role bindings, just-in-time provisioning and SCIM are untouched, because they only ever see the normalised shape.
This is the same move `AgentAuthenticationFilter` and the impersonation provider already make when they present an axonia-issued credential as a `Jwt`.

**The subject claim is fixed at first sign-in.**
It is the key of every role binding, every membership and the RLS subject, so changing it later orphans everyone.
The backend records the chosen claim name with the Organization at creation and refuses to start if the configuration later names a different one.

**One Organization, created at boot, owned by a group.**
On start, the backend creates the configured Organization if it does not exist, through the same seeding the Cloud edition's provisioning uses, so it is born complete as ADR-0012 requires.
Its first Owner binds to a directory group named in configuration, which is ADR-0012's original design and needs no person to exist yet.
Every later start makes sure a binding to the configured owner group exists and never removes one, which doubles as the break-glass path when every Owner has been unbound by mistake.
There is no Organization switching: the frontend never requests an `organization:` scope, and `GET /me/organizations` returns the one Organization.

**What the broker did that the Self-hosted edition does without.**

| Cloud edition capability | Self-hosted edition |
| --- | --- |
| Many sign-in connections per Organization, the login methods wizard, the sign-in test | One connection, configured at deployment |
| Email domain claims and proofs | Not needed: one issuer means one company |
| Listing and ending signed-in sessions | Owned by the identity provider; the page is absent |
| Deleting the sign-in account on erasure | The account belongs to the company; erasure removes axonia's data only |
| Directory groups and photos through the multi-tenant `Axonia-Graph` app of ADR-0014 | Through an app registration the company owns in its own tenant, optional |
| Social and password sign-in | None; everyone signs in through the company |

SCIM stays available and is the recommended source of groups when a person belongs to more groups than the identity provider will put in a token.
The MCP authorization server of ADR-0047 is unchanged: its consent page sits behind the same sign-in as the rest of the app.

## Context

In the Cloud edition, Keycloak earns its place by solving multi-tenant problems: one realm federating many companies' directories plus social and password sign-in, routing a person to the right provider by email domain, and issuing an `org` claim only for Organizations the person belongs to.
None of those problems exists in a deployment that serves one company.
Keeping Keycloak there anyway would ask the company to run, patch, back up and secure a second identity system in front of the one it already trusts.
It would also add a component its identity team has to approve, which is the kind of review this edition exists to pass.

The design keeps everything downstream of the token intact because that is where axonia's security properties live.
Tenant isolation is enforced in the database from the `org` claim, and authorisation from `sub` and `groups` matched against role bindings.
If the Self-hosted edition read a different claim shape in each of those places, every security-relevant reader would need an edition branch and the Cloud edition's tests would no longer cover the Self-hosted edition's path.
A converter at the boundary is the anti-corruption layer ADR-0002 prescribes for exactly this.

Binding the first Owner to a group is the design ADR-0012 chose and the Cloud edition later abandoned for a native bootstrap administrator.
The reason it was abandoned does not apply here.
In the Cloud edition no token carries the customer's group until the customer's directory is federated, and federating it needs an Owner, so an Organization owned by a group was born with nobody able to administer it.
In the Self-hosted edition the issuer is configured before the first start, so the group reaches the very first token.

The audience check is new because the Cloud edition's issuer is a realm axonia owns, where every client is one of its own.
A corporate directory issues tokens to hundreds of applications, and the same signing keys sign all of them.

The subject claim warrants its own rule because Entra's `sub` is pairwise: stable for one application registration, different for another.
It is stable enough for a single deployment, but it is not the identifier SCIM and Microsoft Graph use, which is `oid`.
Choosing `oid` from the start lets a SCIM-provisioned person and a signed-in person meet on one key rather than on an email match.

## Consequences

- `edge/src/auth.ts` gains OIDC discovery, and the Keycloak-only sign-in test routes move out of the shared module into the Cloud Worker.
- The Self-hosted edition needs no Keycloak, no Redis for sessions and no operator realm, which leaves Postgres, the backend, the Node edge, an SMTP relay and optional object storage.
- An Entra app registration is part of installing the Self-hosted edition, and the operator guide documents it: redirect URI, client secret, group claims, optional claims for email, and the audience.
- A company whose identity provider speaks only SAML cannot run the Self-hosted edition without putting an OIDC bridge of its own in front.
- `privacy.AccountErasure` stops calling the identity provider directly and goes through a port whose Self-hosted adapter does nothing.

## Trade-offs

- **One identity provider per deployment.**
  A company with two directories, or with contractors outside its directory, must federate them in its own identity provider first.
  Accepted, because that is where such a company already manages access.
- **Group-based ownership depends on groups reaching the token or SCIM.**
  If the identity provider emits no groups and SCIM is not set up, nobody is Owner.
  The operator guide makes groups a prerequisite and shows how to confirm the claim is present before the first sign-in.
- **Sessions cannot be ended from axonia.**
  A person who wants to sign out everywhere does it in the identity provider.
  The sealed-cookie key remains the operator's lever to end every axonia session at once, as ADR-0036 describes.

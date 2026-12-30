# Roadmap: Edit an SSO connection without re-entering its secret

- **Status:** Superseded
- **Stakeholders:** Customer IT admin (primary, they own the credential and bear the outage); Leadership / Sponsor (a broken corporate login is an escalation); DevOps (they get the support call)
- **Theme:** Enterprise integration (identity)
- **Date:** 2026-07-19

> **Superseded (2026-07-22)** by the move to SCIM-only provisioning behind an
> Axonia-managed Entra tenant. Customers no longer bring their own OIDC client secret,
> so there is no secret to re-supply on edit and the hazard this item describes cannot
> arise. Nothing here was built; the problem was dissolved by the design change, recorded
> in [[docs/adr/0014-enterprise-identity-configured-in-customer-tenant]].

> **Why this exists.** Surfaced by the whole-branch review of the frontend half of
> [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]] (2026-07-19).
> That epic added an identity-provider and directory-tenant pairing to the connection edit form,
> and documented editing as the supported repair path for a half-configured Entra connection.
> Reviewing it end to end showed the repair path is not actually safe to walk, for a reason that
> predates the change: an SSO connection cannot be edited at all without re-supplying the
> customer's provider credentials.

## Problem / Opportunity

Every update to an SSO connection re-pushes a complete provider config to the live Keycloak
identity provider.
`SsoConnectionService.update` builds that config from the request body and calls
`identityBrokerAdmin.upsertConnection` unconditionally, and the admin console's form starts
`issuer`, `clientId` and `clientSecret` empty on edit with all three marked required.

So changing a connection's display name, or setting the directory tenant id on a connection
that is missing one, requires the administrator to retype the customer's OIDC client secret.
axonia deliberately never stores that secret, so there is nothing to prefill and no way for
the administrator to recover it from the product.

That leaves three outcomes, none of them good:

- The administrator has the secret to hand, retypes it correctly, and the edit works.
  This is the happy path and it is the only one that currently exists.
- The administrator does not have the secret, and simply cannot make the edit.
  The documented repair path for a connection stuck on `ENTRA` with no tenant is unreachable,
  and the only remaining remedy is deleting the connection, which tears down the live Keycloak
  identity provider and locks the customer's employees out.
- The administrator types a placeholder to satisfy the required-field validation, saves, and
  **overwrites a working identity provider with a wrong secret**, breaking corporate sign-in for
  the whole Organization.

The third outcome is the dangerous one.
It is reachable from a form that gives no indication that the fields are load-bearing rather
than merely blank, and it turns a cosmetic edit into an outage.

## What exists today

- Roadmap 0019's frontend work added a warning line to the edit dialog telling the administrator
  that the provider credentials must be re-entered to save, and corrected
  [[docs/product/identity.md]], which had claimed the repair could be done without taking sign-in
  down.
  That makes the hazard visible.
  It does not remove it.
- The provider-demotion hazard found in the same review (flipping an `ENTRA` connection back to
  standard re-keys every directory group and releases the tenant claim) is already handled, by a
  confirmation dialog that names the consequence.
  That one is closed and is not part of this item.
- `DirectoryGroupRekeyer.rekeyTo` runs on every update, but it is idempotent when the provider is
  unchanged: it rewrites each key to the value it already holds.
  It is noisy in the logs rather than harmful, and is not the subject of this item either.

## Rough shape

The domain rule to establish is that **an absent credential on update means "leave unchanged",
never "clear"**, which is the same rule the epic already settled for `provider` and `aadTenantId`.
Concretely that suggests:

1. Make the credential fields optional on `UpdateSsoConnectionRequest`, and have the service
   carry forward what Keycloak already holds when they are absent, rather than requiring the
   caller to restate them.
2. Skip the broker `upsertConnection` entirely when nothing the broker cares about changed, so a
   display-name edit does not touch the live identity provider at all.
3. Drop the `isRequired` flags from the edit path in the console and label the credential block as
   "re-enter only to rotate", so a blank field reads as "keep" rather than as an error.

Whether the carry-forward reads the existing config back out of Keycloak or axonia tracks which
fields it has previously pushed is the open design question, and it is the reason this is its own
item rather than a patch: the answer decides whether axonia stays credential-free.

## Open questions

- Can Keycloak's Admin API return enough of an existing identity provider's config to rebuild an
  `upsertConnection` payload without the secret, or does a partial update endpoint remove the need
  to rebuild it at all?
- If neither, does axonia have to hold the client secret to offer safe edits, and is that an
  acceptable trade against the current "secrets never persisted in axonia" property that the
  enterprise SSO design is built on?
- Should rotating a secret be a separate, explicitly-named action rather than a side effect of
  the general edit form, so that overwriting a working credential is always deliberate?
- Does the same reasoning apply to SAML metadata XML, which is also re-supplied wholesale on every
  edit?

## Success signal

A customer IT admin opens an existing SSO connection, changes its display name or supplies a
missing directory tenant id, and saves, without holding their identity provider's client secret
and without any risk to a working corporate sign-in.
Rotating the secret remains possible and is a deliberate, clearly-labelled act.

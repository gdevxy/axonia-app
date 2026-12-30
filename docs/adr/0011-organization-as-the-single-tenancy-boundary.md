# ADR-0011: Organization as the single tenancy boundary

- **Status:** Accepted
- **Date:** 2026-07-16
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

The **Organization is axonia's single tenancy boundary**. There is no tenant above it
and no sub-unit below it. One Organization is one isolation root, and it maps 1:1 to one
Keycloak Organization.

- **Identity.** An Organization is keyed by a stable, slug-like **string** id. It stays a
  string because that is what the signed claim carries; there is no string-to-bigint
  conversion at the boundary.
- **The boundary is a signed claim.** The access token carries `org`, holding the single
  **active** Organization. `OrganizationResolver` reads it and sets the `app.current_org`
  Postgres GUC.
- **The database enforces it.** Every operating table carries `organization_id`, and every
  such table has an `organization_isolation` RLS policy keyed on `app.current_org`. A token
  with no `org` claim raises `MissingOrganizationException` and fails closed with a 401.
- **Uniqueness is organization-scoped.** Natural keys are unique within an Organization, so
  the same slug may exist in two of them.
- **One human is one Keycloak user** (one `sub`) who may belong to **N Organizations**.
  Organizations are **fully isolated peers**; none contains another.
- **Switching is a token re-scope**, not a request header. The frontend silently
  re-authorizes for the target Organization's scope, and Keycloak issues the `org` claim
  only for an Organization the user actually belongs to. Membership is enforced at issuance.
- **Keycloak owns membership.** `identity_user`, keyed `(organization_id, sub)`, is the
  downstream per-Organization directory profile, JIT- and SCIM-synced.
- **`GET /me/organizations` is the one deliberate Organization-agnostic read.** It
  authorizes on `sub` alone, ignores the `org` claim, and runs outside RLS scope, because it
  is what the switcher needs before an Organization has been chosen.

This mirrors Confluent Cloud, which axonia takes as its model:

| Confluent Cloud                                          | axonia                          |
| -------------------------------------------------------- | ------------------------------- |
| Organization (isolation root; one identity may span many) | **Organization**                |
| Environment (sub-unit inside an Organization)             | *no equivalent, deliberately*   |

## Context

This supersedes ADR-0003 and ADR-0006, which together described a two-level model that no
longer exists in the code.

ADR-0003 established the shared-schema discriminator: a `tenant_id` column on every
tenant-owned table, a `TenantContext` seam, and RLS deferred to the enterprise epic. ADR-0006
then split that single concept in two, on the grounds that a parent company with sister
companies authenticates through one corporate directory but needs separate workspaces: the
**tenant** became the identity envelope, and the **organization** became an operating
sub-unit inside it, selected per request with an `X-Axonia-Organization` header.

The two levels did not survive contact with an audit. The outer, tenant boundary was found
rock-solid: a per-query filter plus fail-closed RLS plus a signed claim. The inner
sub-organization boundary was under-enforced, and all of its findings were the same shape.
SCIM `list`/`filter` dropped the organization clause, permitting cross-organization directory
enumeration; group operations ignored the organization entirely; token mint accepted an
unvalidated organization id. Each was a *soft* boundary nested inside a *hard* one, enforced
only by the discipline of remembering to scope every query.

Collapsing the levels eliminates that class of bug structurally rather than patching each
instance, which is why the collapse was preferred over hardening the sub-level. What remains
is a single boundary that is simultaneously the claim, the RLS key, and the unit of
membership, so there is no longer a sub-boundary that code *could* forget to enforce.

The sister-company requirement that motivated ADR-0006's split is still met, but by a
different shape. Each sister company is its own peer Organization; one human holds a single
`sub` across all of them and switches between them; sisters sharing one corporate directory
each carry their own SSO connection naming that same directory. This is what Confluent
itself does: an identity spans Organizations, rather than Organizations nesting inside a
tenant. The capability ADR-0006 wanted survives; only the containment that delivered it is
gone.

## Consequences

- One scoping column, one GUC, one claim. `tenant_id`, `TenantContext`,
  `HeaderOrganizationContext`, the `X-Axonia-Organization` header, and
  `role_binding.scope_type`/`scope_id` are all removed.
- The cross-organization enumeration class of bug cannot recur, because there is no soft
  boundary left to under-enforce.
- ADR-0003's deferred RLS backstop is delivered, keyed on `organization_id`. Its "latent
  isolation risk while enforcement is deferred" trade-off is closed.
- Because the active Organization is a property of the token, the revocation window for a
  switch equals the access-token TTL. Short TTLs matter; refresh re-checks membership.
- Cross-Organization membership, the switcher read, and token-scoped switching are the
  product-visible surface of this decision.

## Trade-offs

- **No grouping layer above Organization.** Nothing models "these Organizations belong to
  one company." There is no group-level administration, no shared billing, and no single
  place to attach one corporate directory on behalf of several sister Organizations, which
  each need their own SSO connection to it. This is accepted deliberately: the only
  alternative on the table was the containment level just removed, whose value was
  administrative convenience and whose cost was a security boundary the code had to remember
  to enforce. Should group-level administration be needed, it must be added as a purely
  administrative grouping that owns no operating data and never becomes an isolation key.
- **One human, one `sub`, across Organizations** depends on Keycloak resolving a person to a
  single user across SSO connections. This is mitigated by adopting Confluent's own
  same-authentication-type constraint, and it forbids cross-IdP account linking by email.
- **Switching costs a round trip.** A silent re-authorize is not free, and it is the price
  of the boundary being signed rather than asserted by a header.
- **Residual naming drift.** The collapse was delivered through a squashed migration
  baseline generated by `pg_dump`, which preserved pre-collapse constraint names. Names such
  as `uq_artifact_type_tenant_label` still say "tenant" while constraining
  `(organization_id, label)`. The same baseline carried forward the `default` Organization
  row that ADR-0006's migration step created, which has no meaning in this model. Both are
  cosmetic residue of the supersession recorded here, not live concepts.
</content>
</invoke>

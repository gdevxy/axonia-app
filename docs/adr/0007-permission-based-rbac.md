# ADR-0007: Permission-based RBAC with group-bindable assignments

- **Status:** Accepted
- **Date:** 2026-06-17
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Relationship:** Builds on [[docs/adr/0006-organization-as-operating-boundary.md]]
  (organizations are the scope of most grants) and complements the per-community
  `ORGANIZER`/`MEMBER` model, which it does **not** replace.

## Decision

We introduce a dedicated **access** bounded context that owns administrative
authorization across the platform. Its model has four parts.

### 1. Permissions — a code-defined catalog

A permission is a `resource:action` pair, **defined in code, not user-editable**.
Resources and actions are an enum-like registry; the initial catalog is:

| Resource         | Actions        | Guards                                            |
| ---------------- | -------------- | ------------------------------------------------- |
| `organization`   | `read`,`write` | viewing / editing organization settings           |
| `member`         | `read`,`write` | viewing users, granting org access                |
| `role`           | `read`,`write` | viewing roles, creating roles, assigning roles    |
| `community_kind` | `read`,`write` | the Community Kinds taxonomy                       |
| `library_type`   | `read`,`write` | the Library Types (artifact type) taxonomy        |

`write` subsumes create/update/delete for now; finer actions can be added to the
catalog later without a model change. Users **compose roles from this catalog**; they
never invent permissions.

### 2. Roles — named bundles of permissions, defined per tenant

A role is a named set of permissions. Role **definitions** live at the **tenant**
level (shared across that tenant's organizations), mirroring how Entra role
definitions are directory-wide. We seed **system (built-in) roles** and allow
**custom roles**:

- **Tenant Owner** — every permission, implicitly across all organizations.
- **Organization Admin** — every permission within an organization.
- **Taxonomy Manager** — `community_kind:*`, `library_type:*`.
- **Member Manager** — `member:*`, `role:read`.
- **Auditor** — every `*:read`.

Custom roles are composed from the catalog by a holder of `role:write`.

### 3. Assignments — subject × role × scope

An assignment grants a role to a subject within a scope:

```
RoleAssignment = (
  subject:  USER | GROUP,        // a specific user, or an IdP group
  subjectId,                     // user id, or IdP group identifier
  roleId,
  scope:    TENANT | ORGANIZATION,
  scopeId                        // null for TENANT, an organization id otherwise
)
```

- **`GROUP` subjects are how "user-group based RBAC" works.** An admin binds an IdP
  group → role → scope; every user whose validated token carries that group inherits
  the grant. `USER` subjects handle individual exceptions.
- **`TENANT` scope** spans all organizations of the tenant (the super-admin tier);
  **`ORGANIZATION` scope** applies to one organization.

### 4. Org access is derived, and enforcement goes through one port

- **Access to an organization is derived, not stored:** a user may enter an
  organization iff they hold ≥1 active assignment scoped to it, or any tenant-scoped
  assignment. This is the link to ADR-0006 — no separate access table.
- A domain-pure **`AuthorizationGate` port** is the single enforcement seam:
  `requirePermission(principal, scope, permission)` (throws the existing
  `ForbiddenException`) and `hasPermission(...)` for queries. A `Principal` carries
  the user id, tenant, resolved IdP groups, and current organization. Other bounded
  contexts depend **inward** on this port (e.g. `CommunityKindService` calls it);
  they do not re-implement authorization.

### Source of truth (the hybrid)

- **axonia is authoritative** for the permission catalog, role definitions, and
  assignments.
- **the IdP is authoritative** for group membership (delivered in the token's
  `groups` claim).
- Binding the two is an axonia-side assignment with a `GROUP` subject. This lets
  group membership be managed where it belongs (the corporate directory) while access
  *policy* stays in the product.

### What this does not change

The per-community `ORGANIZER`/`MEMBER` plane and its `requireOrganizer()` guard are
**orthogonal and unchanged**. They govern *what you do inside one community*; this
ADR governs *administration of an organization and its platform settings*. Unifying
the two onto one permission engine is explicitly **out of scope** (YAGNI) and noted
as a possible future consolidation.

## Context

Today two administrative surfaces — Community Kinds and Library Types — are
**completely ungated** by deliberate deferral (ADR-0005), and the only authorization
that exists is an inline, per-community `requireOrganizer()` check. ADR-0006 gives us
an operating boundary (the organization) to scope administration to. What is missing
is a model for *who may administer what, where*.

The requirements pull in two directions that a naive design would conflate: the user
asked for **granular** permissions (e.g. Kinds R/W independent of Library Types R/W)
**and** for **group-based** assignment driven by SSO. A fixed set of hard-coded roles
satisfies neither cleanly; a free-form ACL satisfies both but is hard to reason about
and audit. The permission-catalog + composable-roles + scoped-assignment shape — the
model proven by Entra and Confluent Cloud RBAC — gives granularity (compose any
roles from the catalog), group binding (the `GROUP` subject), and auditability (a
small closed catalog, named roles, explicit scoped assignments).

Putting authorization in its own bounded context keeps it a true cross-cutting seam:
every other context calls one port and stays ignorant of how grants are stored or
resolved, consistent with the hexagonal stance of ADR-0002.

## Consequences

- A single, auditable model answers "who can do what, where," replacing both the
  ungated taxonomies and ad-hoc guards for the admin plane.
- Granularity is real: any combination of catalog permissions can be packaged as a
  role, scoped tenant-wide or per-organization.
- SSO-group-driven access is a first-class path (`GROUP` subjects), so customer
  admins manage membership in their directory and policy in axonia.
- The `AuthorizationGate` port is the only thing other contexts depend on; the access
  context can evolve (caching, custom actions, RLS interplay) behind it.
- Bootstrapping is handled by seeding a `GROUP` assignment (a configurable IdP group
  → **Tenant Owner**) rather than "first user wins," so the very first administrator
  is determined by corporate directory membership.

## Trade-offs

- **More machinery than fixed roles.** A catalog + roles + assignments is more to
  build and test than three hard-coded roles. Justified by the explicit granularity
  and group-binding requirements; the catalog stays small to bound the cost.
- **Effective-permission resolution is non-trivial.** A user's permissions are the
  union over their direct and group assignments, intersected with the current scope.
  This must be computed correctly and cheaply (resolved once per request into the
  `Principal`); it is the main place bugs can hide and gets dedicated tests.
- **Two authorization planes coexist.** The community plane and the admin plane are
  separate mechanisms. We accept the duplication to avoid a risky migration of
  working per-community logic; the divergence is documented as a known, revisitable
  call.
- **Group identifiers couple to the IdP.** `GROUP` subjects reference IdP group
  ids/names; their stability is the IdP's contract. Mitigated by treating the binding
  as data an admin can repoint, and by the group-sync work in the SSO slice.

# ADR-0008: Access derives solely from role bindings

- **Status:** Accepted
- **Date:** 2026-06-24
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Relationship:** Reaffirms and tightens [[docs/adr/0007-permission-based-rbac.md]]
  (whose "org access is derived, not stored" principle had drifted), and **supersedes
  the organization-membership mechanism** that grew under
  [[docs/adr/0006-organization-as-operating-boundary.md]]. The per-community
  `ORGANIZER`/`MEMBER` plane is untouched.

## Decision

**A role binding is the single source of access.** There is no separate notion of
"organization membership". Everything a person may do, and every organization they may
reach, is derived from the bindings whose subject is them (directly or through a group)
and whose scope covers the organization in question.

Concretely:

1. **One access primitive.** A binding is `(subject, role, scope)` — the artefact ADR-0007
   called an *assignment*, now named a **role binding** to match the mental model the
   industry (Confluent Cloud, Entra) uses: a role bound at a scope. The user-facing verbs
   stay *grant* and *revoke*.

2. **Reach is computed from bindings, never stored.** A caller may enter an organization
   iff a binding covers it — an org-scoped binding to that organization, or any
   tenant-scoped binding (which reaches every organization in the tenant). "Who is in an
   organization" is likewise *derived* from the bindings that reach it. The
   `org_membership` table and its port are removed.

3. **Belonging is a baseline binding.** An ordinary person who is not an administrator
   belongs to an organization by holding a binding to a built-in **Member** role — a role
   that carries no administrative permissions. This keeps "I am part of this org" and "I
   can administer this org" on the *same* axis (bindings) rather than two competing ones.

4. **Breadth is a property of scope, not of the role.** The same role bound tenant-wide
   versus to one organization differs only in reach. The admin UI therefore offers a
   *scope choice* (this organization / all organizations) only where a tenant runs more
   than one organization; a single-organization tenant never sees it.

5. **Provisioning feeds the directory, not access.** SCIM and JIT login maintain only the
   identity **directory** (who exists, which groups they are in). They no longer confer
   organization access as a side effect; a provisioned user gains reach through a group
   binding, the enterprise-standard path.

## Context

ADR-0007 already declared that "access to an organization is derived, not stored… no
separate access table." But the operating-boundary work under ADR-0006 subsequently
introduced an explicit `org_membership` table, written by SCIM provisioning and read by
the authorization seam alongside bindings. The result was **two overlapping mechanisms**
for attaching a person to an organization — membership and binding scope — tangled
together in the reach computation. This made the boundaries fuzzy ("what does membership
grant that a binding doesn't?") and gave the per-grant scope choice no observable meaning
in the common single-organization tenant, where "this org" and "all orgs" coincide.

The product also wants to grow toward an open, self-serve ("Discord-like") mode where a
person signs up, gets their own single-organization tenant, and invites others. A model
in which *joining* is just *receiving a baseline binding* serves both that future and
today's enterprise tenants with one mechanism, where a parallel membership table would
have to be special-cased per mode.

Confluent Cloud's RBAC is the reference model: a binding is `(principal, role, scope-node)`;
breadth is set by the scope you bind at; access is computed by walking the scope tree;
there is no membership concept beside it. axonia's engine was already 90% this shape —
capability was always bindings-only — so the corrective was to remove the one place
(reach) where membership had crept in, not to rebuild.

## Consequences

- **One question, one source.** "What may this person do, and where" is answered entirely
  by their bindings; there is no second roster to keep in sync or reason about.
- **The scope choice becomes meaningful exactly when it matters** — multi-organization
  tenants — and correctly disappears for single-organization ones.
- **The admin surface simplifies.** Managing who is in an organization *is* managing role
  grants; the separate "organization members" management surface is removed, while the
  per-organization member *count* is still derived from bindings.
- **Open mode drops in without rework.** Inviting a person and having them accept is
  modelled as minting a Member binding — the same primitive enterprise tenants already use.
- **Cross-context seam stays clean.** The `organization` context obtains binding-derived
  facts (member counts, org-delete cleanup) through a port it declares and the `access`
  context implements — the same inward-pointing pattern as the enterable-organizations
  seam — so the module dependency still runs `access → organization`, never the reverse.

## Trade-offs

- **"Who is in an organization" is now a computed read, not a stored list.** It is derived
  by intersecting the directory with the bindings that reach the organization. This is the
  intended design, but it makes the roster a query rather than a table; the current
  implementation scans the tenant directory in memory and is bounded for modest rosters,
  with a dedicated read model noted as the scaling path.
- **Every reachable person needs a binding.** With membership gone, a tenant that ends up
  with no bindings would look empty or locked; bootstrapping therefore guarantees a first
  binding (the seeded Tenant Owner group binding, and a Member binding on join).
- **A baseline "Member" role exists mostly to signify belonging.** Today it carries no
  permissions, so it can read as ceremonial; it earns its place once community-plane
  participation rights are cataloged and attach to it.
- **Two authorization planes still coexist.** As in ADR-0007, the per-community
  `ORGANIZER`/`MEMBER` plane remains separate; this ADR does not consolidate them.

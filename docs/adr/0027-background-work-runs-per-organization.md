# ADR-0027: Background work runs per organization, discovered through a narrow privileged read

- **Status:** Accepted
- **Date:** 2026-08-02
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0047-a-voice-for-the-session.md]]

## Decision

**A scheduled job never runs against the primary, RLS-scoped `axonia_app` connection unscoped.**
It discovers which organizations exist through one narrow, dedicated privileged read, then does every other statement inside `OrganizationScope.runAs(organizationId, ...)`, one organization at a time.

`OrganizationScope.runAs` sets `app.current_org` on the current `SecurityContext` and restores the previous value afterward.
It **must wrap the `@Transactional` entry point, never sit inside one already open**.
The GUC is chosen when the transaction acquires its connection, so a scope entered after that point is silently ignored - the transaction keeps whatever, or nothing, was set before it started.
This is why the communication sweep's per-organization unit of work, `SweepUnit`, is its own Spring bean rather than a private method: `CommunicationSweep.tick()` calls `OrganizationScope.runAs(organizationId, () -> unit.run(organizationId))`, and only because `unit` is a distinct bean does that call go through the `@Transactional` proxy at all.
A self-invoked `@Transactional` method bypasses the proxy entirely, and the wrap would do nothing.

Discovery itself runs through a second, deliberately tiny connection pool - a dedicated role granted `SELECT` on `organization.id` and nothing else, following the precedent `BackofficePersistenceConfig` set for `axonia_backoffice_read`.
That is the only cross-tenant read in the feature.
It returns identifiers only, and everything downstream runs inside a proper per-organization scope.

This is the first scheduled work axonia has ever run (`@EnableScheduling` arrives with it), and the pattern above - narrow privileged discovery, then `OrganizationScope.runAs` wrapping a distinct transactional bean, one organization at a time, each wrapped in its own `try/catch` so one tenant's failure cannot abort the tick for the others - is what every later job copies.

## Context

Every table in the schema, including `organization` itself, carries an `organization_isolation` row-level-security policy keyed on `current_setting('app.current_org')`.
That is airtight for a request, which always arrives with a tenant already known from the caller's token.
It is not airtight for a background job, which starts knowing no tenant at all - discovering which organizations exist is the very first thing it has to do, and there is by definition no `app.current_org` to scope that first read to.

A job that connects as `axonia_app` with no GUC set does not get an error telling it so.
`current_setting('app.current_org', true)` returns `NULL` when unset, `organization_id = NULL` is never true in SQL, and RLS quietly filters out every row on every table.
As `EnterpriseProvisioner` already documents at length for a different codepath, an unscoped connection under RLS **sees zero rows everywhere, silently, rather than failing**.
A sweep written against that connection would compile, deploy, and run forever doing nothing, with no exception, no failed test, and no log line pointing at the cause - the worst kind of bug, because nothing about running it tells you it is broken.

The design first drafted this sweep as "a deliberately cross-tenant query [that] drains every organization's due work in one pass".
That framing did not survive contact with RLS: there is no query shape that is simultaneously cross-tenant for reading who exists and correctly tenant-scoped for reading and writing what belongs to each of them.
The two had to be separated - a narrow, explicitly cross-tenant discovery step, and a per-organization scope for everything after it.

## Consequences

- A background job has exactly one place it is allowed to be cross-tenant: the discovery read, through its own tiny pool.
  Every other statement it runs is bound to one organization's RLS scope, the same as a request would be.
- `OrganizationScope.runAs` wrapping the `@Transactional` boundary, rather than the reverse, is now a hard rule for any future scheduled work, not a detail specific to this feature.
  Getting it backwards does not throw; it silently scopes nothing, which is exactly the failure mode this ADR exists to close off.
- One tenant's failure - a bad template, a transient SMTP outage - is caught per organization and logged with only the organization id and the exception's class name, never anything about a message.
  It does not abort the tick for every other tenant.
- `FOR UPDATE SKIP LOCKED` on the claim inside each organization's scope costs nothing with a single backend instance running today, and is what makes a second instance safe rather than catastrophic, whether that is a redeploy's briefly-overlapping old and new instance or two organizations' drains running at the same moment.
- Tests that assert this pattern connect as `axonia_app` itself rather than the Testcontainers superuser the rest of the suite uses, because the superuser bypasses RLS by table ownership and would pass a sweep that sees nothing in production just as easily as one that works.

## Trade-offs

- A second datasource, and a second database role with its own narrow grant, is genuine operational surface a single-pool design would not have: another connection pool to size, another role to provision per environment, another thing a migration or an environment setup can get wrong.
  It is accepted because the alternative - reusing `axonia_app` for discovery - is not a shortcut, it is the silent-empty-result bug described above, wearing a disguise.
- The sweep iterates every organization every tick.
  That is the right cost at the tenant count axonia runs today and the wrong one at a much larger count; the discovery read is what narrows before that matters, and nothing about this ADR forecloses adding a cursor or a batching window to it later.

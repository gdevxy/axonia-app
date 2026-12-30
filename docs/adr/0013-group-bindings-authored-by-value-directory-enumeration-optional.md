# ADR-0013: Group bindings are authored by value; directory enumeration is an optional enhancement

- **Status:** Accepted (amended 2026-08-30, see Amendments)
- **Date:** 2026-07-21
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

A role binding to an identity-provider group is authored **by value**. The
value an administrator binds is the group claim value that the Organization's
identity provider asserts at sign-in, which is the same value a binding's
`subject_id` and a directory group's `reconciliation_key` already hold by
construction (see [[docs/roadmap/0032-enterprise-groups-actually-carry-roles]]).
An administrator can always type or paste that value directly, so authoring a
binding **never requires enumerating the customer's directory**.

Directory enumeration - a group picker that suggests real groups by display
name - is an **optional enhancement layered on top of** value entry, never a
precondition for it. When a directory source is available, the same field turns
into an autocomplete; it still accepts a typed value that is not in the list, so
the enhancement only ever *adds* suggestions and never removes the baseline.

The picker's source is **resolved deterministically from the Organization's
connected integrations**, in this precedence, rather than by a runtime,
error-driven fallback:

| Order | Source when it applies | What it lists |
| ----- | ---------------------- | ------------- |
| 1 | SCIM directory has synced groups | The provisioning-scope set, so every suggestion is bindable |
| 2 | Provider is Entra and the Graph app is configured | The whole tenant, live from Microsoft Graph |
| 3 | ~~Provider is Keycloak~~ | ~~axonia's own realm (native / hub / social) groups~~ (retired, see Amendments) |
| 0 | none of the above | No suggestions; direct value entry (always present underneath 1-3) |

Because the source is decided from connection state, the page can *state which
source it used*. A directory source that is absent, unconfigured, or (for Graph)
not yet consented in the customer tenant resolves to step 0 - plain value entry -
rather than surfacing as an error.

## Context

Opening the Group access page for an Entra-connected Organization returned a 500:
the page called Microsoft Graph to list the tenant's groups, and axonia's own
Graph app registration credentials (`axonia.idp.entra.client-id/secret`) were
unset, so the client-credentials token request was rejected. That is
[[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]]'s
gap #3 - an unfinished go-live step - but it exposed a deeper design question:
the page treated a live directory enumeration as a *hard dependency* of the
core act of binding a group to a role.

Two independent findings said that dependency is wrong.

First, the value a binding must carry is already known to axonia without any
directory call. Role resolution keys on the group claim the sign-in asserts, and
a binding's `subject_id` is defined to equal that value. Enumerating the
directory only helps an administrator *discover* the value; it is not needed to
*store* it.

Second, the two reference vendors in this space do not enumerate at all.
Datadog's group-to-role mapping ("AuthN Mappings") reads the SSO assertion and
has the administrator **type** the attribute value, explicitly because Datadog
only ever sees one user's assertion and so cannot present the full group list.
Confluent Cloud's Group Mapping is likewise assertion-driven, with the
administrator specifying the group name or a match expression by hand. In both,
SCIM is a separate, optional provisioning path, not the mapping source. axonia's
enumerated picker is therefore *more* than the market offers - a genuine
convenience - but it is precisely the part that requires the Graph app plus
customer consent, and letting it gate the whole page inverted the priority.

The remaining question was how to choose a source when more than one exists.
A fully onboarded Entra Organization commonly has **both** SCIM (directory sync)
and Graph (which is also load-bearing for avatar photo sync,
[[docs/roadmap/0023-entra-graph-avatar-sync]]) connected at once, so "which
wins" is a real decision. A reactive "try Graph, fall back to SCIM on error" was
rejected: it is non-deterministic, hides which data the administrator is looking
at, and would silently change source on a transient Graph failure. Resolving the
source from connection state up front is both more robust and legible.

This decision refines, but does not disturb, the access model. Roles still derive
solely from role bindings ([[docs/adr/0008-access-derives-solely-from-role-bindings]])
and still resolve from the asserted group claim at sign-in, with SCIM-synced
membership as the overage supplement only. Nothing here touches the authorization
path; it governs only how an administrator *authors* a binding.

## Consequences

- The Group access page works for every connection shape - SAML-only, OIDC,
  no-SCIM, no-Graph, or Graph-not-yet-consented. The worst case is that the
  administrator types the group value and receives no autocomplete, not a 500 or
  an empty dead-end.
- The Graph app registration stops being a prerequisite for binding groups. It
  remains required for avatar photo sync and continues to power the picker for an
  Entra Organization that has not connected SCIM.
- When SCIM is connected, the picker shows only the provisioning-scope set, so
  every suggested group is one that can actually resolve to a role - structurally
  avoiding the onboarding trap of binding a group the directory never asserts
  (the standing warning from
  [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]]).
- The page can tell the administrator which source produced the suggestions, and
  can mark a value-authored binding as not yet observed in any sign-in, because
  provenance is known deterministically rather than inferred.
- axonia stays on-market: its bind path is assertion-value-based like Datadog and
  Confluent, while its optional picker remains a differentiator rather than a
  liability.

## Trade-offs

- Binding by a raw value (an object-id GUID or a name) is easy to mistype, and a
  wrong value fails silently - the binding simply never matches a sign-in. The
  picker mitigates this where a source exists; where none does, the page must
  lean on helper text ("read the value off a member's first sign-in") rather than
  validation, because there is nothing to validate against.
- The routing seam grows from "one group source per `IdpProvider`" to "resolve
  the source from connection state," which is a real (if contained) change to how
  directory listing is dispatched.
- Keeping direct entry always available means the page cannot guarantee that a
  bound group exists in the customer's directory. That is an accepted cost: the
  same property is what lets the page function without a directory integration at
  all, and it matches how the reference vendors operate.

## Amendments

- **Amended 2026-08-30, retiring row 3 of the precedence table.**
  There is no longer a Keycloak-backed group source at all.
  Row 3 assumed axonia's own realm could stand in as a customer's directory, and it cannot: the realm named by `axonia.idp.keycloak.realm` is a single deployment-level coordinate shared by every tenant, not a per-Organization one.
  A brokered customer realm's groups reach axonia only in the token's `groups` claim; axonia's realm never mirrors them.
  So what row 3 actually listed was axonia's own platform-internal realm groups, offered identically to every Organization that fell through to it.

  Two populations fell through, and it was wrong for both.
  A hub has no SSO connection at all, which resolved to `KEYCLOAK` by default, so every self-serve community owner was offered a picker of platform groups.
  An enterprise tenant with SSO but neither SCIM nor Entra fell through the same way.
  Dropping a group from `axonia-realm.json` does not remove it from such a picker either: the realm import strategy is skip-if-exists, so an edited file never reaches a realm that already exists.

  Both now resolve to source `NONE` - direct value entry, which the Decision above already establishes as the baseline that never goes away.
  `GroupSource` has no `KEYCLOAK` member and `KeycloakDirectoryAdapter` is deleted; `RoutingIdentityProviderDirectoryTest` registers a Keycloak source that fails the build if it is ever consulted.

  The decision this ADR records is unchanged: enumeration was always the optional enhancement, and one source turning out to be unsound removes an enhancement rather than a capability.

- **Amended 2026-08-30, group bindings are enterprise-only.**
  Group access is not offered to a hub organization in any form.
  A hub brokers no directory, so no token reaching it can carry a `groups` claim for `DefaultAuthorizationGate` to match, and a `GROUP` binding written there is unreachable by construction - it would grant nothing, forever, while reading on the page as a live grant.
  `RoleBindingService.create` refuses a `GROUP` subject in a hub, `GroupBindingService.list` answers `404` there, the settings rail drops the section by kind, and the route redirects.

  Deletion of an existing binding stays open: it only ever de-escalates, and it is the escape hatch for anything historic.
  This does not go through `Permission.ENTERPRISE_ONLY` the way SSO and SCIM do, because the surface rides `role:read`, which a hub legitimately holds for its Roles page.

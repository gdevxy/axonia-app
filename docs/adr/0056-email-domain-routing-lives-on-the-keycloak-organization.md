# ADR-0056: Email-domain routing lives on the Keycloak Organization

- **Status:** Accepted
- **Date:** 2026-10-06
- **Scope:** Repository-wide (`backend/` broker adapter, `backend/keycloak/` extension and scripts, the production Keycloak image)
- **References:** [[docs/adr/0038-axonia-ships-a-keycloak-server-extension.md]], [[docs/roadmap/0035-route-every-email-domain-a-connection-declares.md]]

## Decision

**From Keycloak 26.8 on, axonia routes an email domain to a connection's identity provider by binding the Keycloak Organization's domain to that provider, and writes nothing about routing onto the provider itself.**

| Fact | Before (Keycloak 26.7) | Now (Keycloak 26.8) |
| --- | --- | --- |
| Which provider a domain selects | `kc.org.domain` in the provider's config | the Organization domain's `identityProviderAlias` |
| Whether a matching address is sent there | `kc.org.broker.redirect.mode.email-matches` in the provider's config | the Organization domain's `autoRedirect` |
| Which Organization a provider belongs to | the provider's `organizationId` | the provider's `organizationLinks` |

Five rules follow, each held in one place in the code:

1. **One identity provider per routable domain stays.**
   Keycloak 26.8 would let one provider serve every domain of a connection, but axonia keeps the one-provider-per-domain shape roadmap 0035 introduced.
2. **Domains are routed after the providers are linked.**
   `KeycloakOrganizations.route` runs once every provider of the write is written and linked, because Keycloak refuses to bind a domain to a provider not linked to the domain's Organization.
3. **A connection's write decides only its own bindings.**
   `OrganizationRouting` binds the connection's routed domains to its own aliases and unbinds a domain still bound to one of its aliases that it no longer routes.
   Every other domain is sent back exactly as Keycloak holds it, including a sibling connection's binding.
   Because that is a read-modify-write of state shared by every connection on the Organization, each write, a connection's deletion included, runs under `OrganizationRoutingLock`, a transaction-scoped advisory lock per Organization, so a second write reads the domains only after the first has committed.
4. **Links are written `MANAGED` with auto-membership.**
   `KeycloakOrganizations.linkIdentityProvider` writes this setting explicitly, and verification asserts it.
5. **The extension reads routing from Keycloak's Organization model.**
   `SuccessionLinkAuthenticator` asks `OrganizationProvider` whether an address's domain is routed to the arriving alias. It never reads a key the backend writes.

## Context

Keycloak 26.8.0 changed the Organizations data model.
The single `IDENTITY_PROVIDER.ORGANIZATION_ID` became a many-to-many `ORG_IDENTITY_PROVIDER` link with settings of its own, and domain routing moved into new `ORG_DOMAIN.IDP_ID` and `AUTO_REDIRECT` columns.
The upgrade's migration (`JpaUpdate26_8_0_DomainIdpRoutingMigration`) moves every existing `kc.org.domain` and email-match key onto the domain, then deletes the keys from every provider.
So production comes through the upgrade still routing, on the new columns.

Measured against a live 26.8.0, the admin API still accepts `kc.org.domain` and `kc.org.broker.redirect.mode.email-matches` on a provider and stores them verbatim.
The Organization's domain then shows no provider and `autoRedirect: false`, so the keys route nobody.
That is why the old provisioning code would have failed silently rather than loudly.
Only verification noticed, because it read the `organizationId` field that no longer exists: 20 broker tests failed against the new image.

A `PUT` of an Organization overwrites every held domain's binding with what the body says.
A domain list sent as bare names, the shape the 26.7 reconciler wrote, therefore unbinds every connection on the Organization.
Rule 3 exists because of that.
It also preserves the 26.7 property that one connection's save never touched a sibling's routing, which then lived on the sibling's own provider.

Pre-existing links are migrated as `MANAGED` with auto-membership, which is how every brokered member joined an Organization before the setting existed.
A link created through the admin API defaults to `UNMANAGED`.
Without rule 4, a connection saved after the upgrade would admit its members differently from one saved before it, and would not send a managed member back to their home provider on the next sign-in.

## Consequences

- The premise in [[docs/adr/0038-axonia-ships-a-keycloak-server-extension.md]]'s Context and in roadmap 0035, "`kc.org.domain` holds exactly one name", is no longer what holds the one-provider-per-domain shape in place.
  The reasons in Trade-offs do.
- Verification reads the Organization for every provider, routed or not.
  A routed provider's domain must name it with `autoRedirect`, no domain the connection does not route to it may still name it, and its link must name this connection's Organization.
- The Keycloak image and the backend must deploy together.
  The new backend writes a domain shape that 26.7 does not know, and the old backend rewrites the domains in a shape that unbinds them on 26.8.
  The cutover steps are in [[backend/keycloak/README.md]].
- `configure-idp-order.sh` and `backfill-connection-marker.sh` recognise a customer connection by a non-empty `organizationLinks`.

## Trade-offs

- **Keeping one provider per domain is now a choice, not a constraint.**
  Collapsing a connection onto one provider would orphan every member's `federated_identity` row on the aliases that went away. Those rows are the identity links `SsoAliases` exists to protect.
  It would also lose the per-route scope of a succession rewrite (`SuccessionMatch`), which is declared per domain.
  The cost is several providers carrying the same credential, which `KeycloakProviderReroute` already copies across.
- **Carrying sibling bindings across means trusting Keycloak's current state for them.**
  The alternative was to re-assert every sibling's binding from axonia's own rows.
  It was rejected because one sibling provider deleted out of band would then fail every write on the Organization with a 400.
- **Verification costs one more admin-API read per unrouted provider.**
  It is accepted because every write provisioning makes gets an assertion, and unbinding a domain is a write.
- **Keycloak 26.8 now refuses some arrivals before axonia's authenticators run.**
  Its organization member validator rejects, at the profile review, a brokered address on a domain the arriving provider's Organization does not bind to it.
  A succession's members arrive under the successor's own domain, so the succession is unaffected, but `AliasLinkingProbeTest` had to restate two drives that used to arrive under the old domain.

# Roadmap: The provider did not change, only the domain did

- **Status:** Shipped
- **Stakeholders:** Customer IT admin (primary, they add the domain and are told to build a second connection for an identity provider they did not change); Member (secondary, they are the one who ends up as two people if the admin follows that advice); axonia operator (secondary, they take the call about a migration that fragmented a roster)
- **Theme:** Enterprise integration
- **Date:** 2026-09-08
- **Origin:** Found while adding a second domain to an Entra SAML connection, after [[docs/roadmap/0074-the-rename-that-made-a-stranger]] shipped the linking that a domain migration depends on.
- **Follows:** [[docs/roadmap/0035-route-every-email-domain-a-connection-declares]], which established that one connection can cover several domains. This item is about the console never being able to write the second one.
- **Sibling:** [[docs/roadmap/0078-the-subject-that-was-an-address-all-along]] covers the other half of the same migration, whether the person crossing between the two domains stays one person.

## Problem / Opportunity

A company keeps its identity provider and changes its domain.
The Entra tenant is the same, the enterprise application is the same, the credential is the same, the certificate is the same.
One field differs: which email domain routes to it.

Axonia's model handles this.
`ConnectionRoutes.assign` mints one Keycloak identity provider per routable domain, because `kc.org.domain` holds exactly one name, and `KeycloakIdentityBrokerAdapter.java:347` records that as the reason the split exists at all.
`sso_connection.email_domains` is a list.
Nothing about routing several domains through one connection is unbuilt.

The console cannot write it.
Declaring a domain goes through `SsoConnectionService.updateDetails`, which calls `rerouteConnection` rather than `upsertConnection` so that a caller with no credential cannot blank the customer's stored provider configuration.
That path cannot bring a new identity provider into being, so it refuses at `KeycloakProviderReroute.java:104`:

> This connection already routes a domain. Routing a second one sets up another identity provider, which needs the connection's credentials, so it cannot be done from here yet.

The credentialed path could provision it, but no console flow sends a changed domain list through it: `frontend/src/features/admin/domain/connection-update.ts:26` carries `emailDomains` forward untouched from both the Credentials step and the Connect handback.
So the second domain has no route to existence from the console at all, in either direction.
`DomainsStep.tsx:118` hides the action rather than offering a guaranteed refusal, and `DomainList.tsx:16` states the limit where an administrator meets it.
That is the honest handling of a limit, and it is still a limit that should not exist.

## What was measured

Nothing was driven.
This item rests on reading the console against the code that serves it, and every claim below names the file it came from.
The refusal itself was reached on an Entra SAML connection with one domain routing and a second one proved.

- The refusal is `KeycloakProviderReroute.owned`, `backend/src/main/java/dev/axonia/identity/internal/KeycloakProviderReroute.java:103-105`, thrown when the derived alias resolves to no provider.
- The reroute path already reads the existing provider back **with its full stored configuration, credentials included**, and writes it back unchanged: `configOf` at `:154` copies every key, and `put` at `:130` replaces only the routing keys and the display name.
- The adapter already has both write arms: POST to create, PUT to update, at `KeycloakIdentityBrokerAdapter.java:291-303`.
- A second ENTRA connection to the same tenant is not a workaround. `V12__sso_connection_tenant_index_excludes_drafts.sql` makes `aad_tenant_id` unique across all non-DRAFT rows globally, and `EntraTenantGuard.requireTenantPairing` rejects a blank tenant on an ENTRA connection, so the second connection conflicts the moment it leaves DRAFT.
- The current state of the limit is recorded in `docs/product/identity.md:963`.

## Why it matters

The workaround the console currently points at is worse than the limit it works around.

"Another needs a connection of its own" sends the administrator to build a second connection, and a second connection carries a different `axonia.connection` marker.
`SiblingAliases.of` scopes automatic linking by exactly that value, so two connections are not siblings and `SiblingLinkAuthenticator` cannot fire between them.
0074 measured this rather than reasoned about it: line 133 records that giving the second SAML alias a connection of its own fails that drive and only that drive, stopped at the "Account already exists" screen.

So the product ships a sentence that, followed literally, disables the protection 0074 built for the very scenario that produces the sentence.
A domain migration is the commonest reason a connection needs a second domain, and it is the case where losing the linking costs the most: axonia keys a person on the subject, carried as a column in eighteen tables of the baseline schema.

There is a second cost, smaller and more immediate.
A `GENERIC_SAML` connection claims no tenant, so it reads no Microsoft Graph: no group-conferred roles, no photo sync, no directory access for anybody signing in on the new domain.
The administrator is not told that, because from the console's point of view they simply made a connection.

## Why no credential is needed, and the one protocol where it is

Every identity provider of one connection is the same upstream provider with a different `kc.org.domain`.
That is not an approximation, it is the stated design: `KeycloakIdentityBrokerAdapter.completeConfig` writes the same configuration to every alias and varies only the routing keys, and `KeycloakProviderReroute` exists precisely because that configuration can be carried across without being understood.

The refusal's own reasoning says the problem is emptiness, not absence of a credential: *"Inventing an empty one here would fail every sign-in routed to it while the row looked like a working route."*
Cloning the connection's existing provider is not inventing an empty one.
It is the same act `put` already performs on every alias that does exist, addressed to an alias that does not yet.

The credential is held by Keycloak, and the reroute path already reads it back and writes it forward.
It was never the caller's to supply.

**That holds for SAML and fails for OIDC**, which the first draft of this item got wrong.
Keycloak answers `**********` rather than a stored secret and restores the real value only when that mask is written back to the *same* provider.
A create has no stored value to restore, so a copy would store the mask itself as the client secret and every sign-in routed to the new provider would fail its back-channel token call while the console reported a healthy route.
That is measured rather than deduced: `AliasLinkingProbeTest.createAlias` hit exactly this against a real Keycloak and had to substitute the committed realm's secret to get a working clone.
A SAML registration carries no masked key at all.

So the copy serves SAML, refuses on the mask itself rather than on the protocol, and OIDC keeps a limit that is now stated for the right reason.

## What to build

- **Clone the sibling instead of refusing.** When `read` returns null for a derived alias and the connection's base alias resolves to a provider, take that provider's stored representation, replace the alias and the routing keys, and POST it. The `ownedAliases` conflict check at `:106` still guards an alias somebody else holds, and an alias nothing resolves to is held by nobody, so the security property is unchanged.
- **Decide what a connection with no provider at all means here.** `apply` already treats "no route and no provider under the base alias" as a SAML draft with nothing to do. A clone has no source in that state and must keep behaving as it does today rather than inventing one.
- **Drop the console ceiling.** `canTakeAnother` in `DomainsStep.tsx:118` and `ONE_DOMAIN_FOR_NOW` in `DomainList.tsx:16` both exist only to state this refusal, and both go when it does.
- **Correct `docs/product/identity.md:963`,** which currently records the limit as the product's behaviour.
- **Keep the console ceiling for OIDC alone,** with a sentence naming the credential rather than the old per-connection limit.

## Explicitly not doing

- **Not making a second connection work better.** The second connection is the wrong shape for a domain migration and this item should remove the reason to reach for one, not smooth the path to it. A customer who genuinely runs two different identity providers still gets two connections, which is correct and unaffected.
- **Not touching the alias derivation.** `SsoAliases.forDomain` and the base-alias grant in `ConnectionRoutes` are what make the clone addressable in the first place, and they already work.
- **Not lifting the credential rule.** `updateDetails` must still never carry a provider configuration. This item is about the one write that path cannot currently make, not about relaxing what it is allowed to send.

## Open questions

- **How many domains is a connection allowed?** Nothing here bounds it, and each one is a Keycloak identity provider the realm carries forever until the domain is withdrawn. A cap may be worth stating explicitly rather than discovering.
- **What happens to a cloned provider when the source is re-keyed?** An `update` with a new credential rewrites every alias from the supplied configuration, so the clone converges. Worth confirming rather than assuming, because a stale clone is a working route signing people in against a retired certificate.
- **Should the console say what a second domain provisions?** It creates a second identity provider in the customer's realm, and today the administrator sees only a domain appear. Silence is probably right, but it should be a decision.
- **Does the Entra enterprise application need anything?** Both aliases consume assertions at different ACS URLs under one entity id. Whether a second Reply URL must be added on the customer's side, or whether it is already covered, is the one part of this that lives outside axonia and has not been checked.

## What shipped

- **`KeycloakProviderReroute` copies instead of refusing.** An alias that resolves to nothing is created by POSTing the connection's own base-alias provider with the alias and `kc.org.domain` replaced, and its mappers copied after it. Ownership is now asked only of an alias that exists, which is the rule `KeycloakIdentityBrokerAdapter.writableAlias` already applied on an upsert; the two paths disagreeing about that is what produced the refusal.
- **Two refusals remain, and they are different.** `SSO_ROUTE_NOTHING_TO_COPY` for a connection with no provider anywhere, and `SSO_ROUTE_NEEDS_CREDENTIALS` for one whose provider carries a masked secret. The mask is found by value, so whatever Keycloak decides to mask stays covered.
- **A created provider is deleted again if the same call later fails.** The caller's transaction rolls back, so the row naming the new alias is gone and the next attempt would no longer own it; left standing, every retry would answer `sso_alias_in_use` forever. The alias is recorded as ours only after the POST succeeds, so a 409 - somebody claimed it between this call's read and its write - deletes nothing.
- **The console ceiling is now protocol-shaped.** `canTakeAnother` is true for SAML, and for any connection declaring nothing yet.

## Still owed

- **OIDC.** `SsoConnectionService.update` takes both a credential and a domain list and would provision the second registration, but every console step reaching it carries the stored domains forward unchanged (`connection-update.ts`), so re-saving credentials adds no domain. Routing a second domain on an OIDC connection is reachable through the API alone. Closing it means letting the Domains step hand a pending declaration to a credentialed save, which is a slice of its own.
- **No drive at a real Keycloak.** Every assertion here is against `MockRestServiceServer`, so what is proved is the HTTP conversation, not that Keycloak accepts a stored representation minus its `internalId` as a create. That is exactly the class of thing the masking defect turned out to be, and it was caught by reading an existing drive's comment rather than by a test of this change.
- **[[docs/roadmap/0078-the-subject-that-was-an-address-all-along]] is not addressed.** Both domains now route on one SAML connection, and whether a member crossing between them stays one person is still open.

## Success signal

An administrator proves a second domain on a live SAML connection, presses one button, and both domains route sign-in through the same connection with the same credential and the same provider.
A member whose address moves from the first domain to the second signs in and is the same person, with the same subject and the same history, because both aliases belong to one connection and `SiblingLinkAuthenticator` recognises them.
No `GENERIC_SAML` connection is created, no Graph access is lost, and nothing in the console tells anybody to build a second connection for an identity provider that did not change.

Partly met. It holds for SAML, and OIDC keeps the limit under "Still owed" above.

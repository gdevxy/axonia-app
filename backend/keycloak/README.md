# Keycloak

The production realm is **code**. See [[docs/adr/0010-production-deployment-topology]].

- `axonia-realm.json` bootstraps the production realm (`axonia`) on first boot only.
  The import strategy is skip-if-exists and must never be changed to overwrite: the product creates
  identity-provider brokers in this realm at runtime, and an overwriting import would destroy every
  customer's SSO connection.
- Structural changes (clients, roles, mappers, themes, user profile) are made by a committed,
  idempotent script run against the Admin API, never by clicking in the production console.
  A removal needs one exactly as much as an addition does: skip-if-exists means deleting something
  from this file does nothing to a realm that already exists.
- **Two of those scripts are permanent**, because what they write has no representation in a realm
  export at all and a realm created from scratch needs them as much as a deployed one:
  `configure-web-client.sh` gives a confidential web client the secret the edge
  Worker knows (the export deliberately commits none, so an unrun realm holds a random one) and is
  how that secret is rotated afterwards, and `configure-first-broker-login.sh` builds the
  `axonia first broker login` flow and binds it at realm level.
  A realm file could declare that flow but could never register the authenticators it names:
  `axonia-sibling-link` and `axonia-succession-link` exist only because the jar built from
  `extension/` is on the server's provider path, which is a property of the image, so the export half
  has nothing to stand on here.
  The script installs both, in that order, ahead of `idp-create-user-if-unique`, and reads the whole
  sequence back rather than each step on its own: the order is the behaviour, and a subflow that
  creates a new local user before a link is attempted is the defect all of this exists to end.
  A Keycloak upgrade that changes the built-in first-broker-login flow leaves that copy stale, and a
  plain re-run does **not** refresh it: the copy already exists, so the script leaves it alone and
  reports green against the old snapshot. Retaking the copy is a separate, deliberate act, and the
  script has a switch for it: `RECREATE_FLOW=1` unbinds the realm, deletes the copy and builds a new
  one from the current built-in. It is destructive, so it is off by default and wanted only after
  such an upgrade.
- **The rest are one-shot repairs for a realm that predates a change.**
  They are deleted once no realm needs them.
  Delete a repair only against an Admin API read-back of every realm it names, never on the strength of a run against the local compose Keycloak.
  The four below remain.

  `configure-admin-api-scope.sh` gives `axonia-svc` the `kc-admin-api` client scope as a default
  scope. Since Keycloak 26.8.2 the Admin REST API accepts only tokens carrying that scope's audience,
  so without it every backend call to the Admin API answers 401: SSO connections, organizations
  and sessions all fail. The scope only exists from 26.8.2 on, so the script refuses an
  older server.
  ```bash
  KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
    backend/keycloak/configure-admin-api-scope.sh axonia
  ```
  **Run it as soon as a realm is on 26.8.2 or newer.** The backend's Admin API calls fail until it
  has run. Safe to re-run: a client that already has
  the scope is not written. A running local stack takes it with `axonia-dev` and
  `KC_BASE_URL=http://localhost:8081`.

  `configure-entra-tid.sh` adds the `entra_tid` user-profile attribute and the `entra-tid` protocol
  mapper. Without them `EntraTenantProof` never sees the `tid` Microsoft issued the token for, so no
  Entra directory is ever proved: every Entra **OIDC** sign-in test fails with `TENANT_NOT_PROVED`,
  and Graph group discovery and avatar photo sync stay off for every customer. Entra SAML connections
  are unaffected, since they prove no tenant either way.
  ```bash
  KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
    backend/keycloak/configure-entra-tid.sh axonia
  ```

  `backfill-connection-marker.sh` backfills the `axonia.connection`
  config key onto every identity provider that predates it. `KeycloakIdentityBrokerAdapter.upsertConnection`
  writes that key on every provider it touches, but a connection nobody has edited since roadmap 0074
  is never touched, so without this repair the fix works for new connections only.
  ```bash
  KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
    backend/keycloak/backfill-connection-marker.sh axonia
  ```
  Safe to re-run: a provider that already carries the marker is left untouched, and the script reads
  every provider back at the end and refuses to report success unless the marker landed. Delete it,
  the same as the scripts above, once every environment has taken it.

  `BrokerConfigAssertions.providerConfig` asserts `axonia.connection` by equality, so until it has run
  a connection without the marker fails `SsoConnectionService.verify` with an "axonia.connection not
  set" detail. Health is diagnostic only and the write path is unaffected.

  `configure-idp-order.sh` gives each realm-level identity provider the `guiOrder` the realm files
  now declare (`google` 1, `github` 2). Keycloak sorts login buttons by `guiOrder` alone, and without
  one the password step reads them out of an unordered cache, so the two buttons can swap places
  between the username and the password step. It writes `config.guiOrder` and nothing else, and its
  read-back proves every provider is otherwise field-for-field what it was.
  ```bash
  KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
    backend/keycloak/configure-idp-order.sh axonia
  ```
  Safe to re-run: a provider already at its position is not written. A running local stack takes it
  with `IDP_ORDER="google github customer-acme customer-acme-saml"` against `axonia-dev`, since that
  realm also carries the customer-acme fixtures; a freshly created one already has the order from
  `axonia-dev-realm.json`.
- **`configure-first-broker-login.sh` is what turns roadmaps 0073 and 0074 on.** It is one of the two
  permanent scripts above. Without it the extension sits loaded and unreferenced and every gate is
  green, because nothing in the running realm names the authenticators.
  ```bash
  KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
    backend/keycloak/configure-first-broker-login.sh axonia
  ```
  **An ordinary re-run is safe, and is how a realm gains an authenticator added later.** An
  authenticator is added only where the subflow does not already hold it, and nothing is moved when the
  order read back already starts with the intended sequence, which is also how a flow somebody
  reordered by hand is repaired. `FirstBrokerLoginFlowTest` pins that by running the script twice and
  comparing the executions. `RECREATE_FLOW=1` is not wanted for this: it exists for a copy left stale
  by a Keycloak upgrade, it is destructive, and it unbinds the realm for the length of the rebuild.
- Per-customer SSO connections are runtime data owned by the `sso_connection` table. They never
  appear in this file.

The dev realms (`axonia-dev-realm.json`, `customer-acme-realm.json`) are for `compose.yaml` only.

### `duplicateEmailsAllowed`

Declared `false` in both realm files and asserted by `RealmEmailUniquenessTest` against the running test realm.
Connection succession matches a member by address, so an address naming two people would let one member's arrival land on another's account.
It finds only members whose address the earlier connection stored, so a member who signed in there before the domain was proven is not matched by address.
The import is skip-if-exists, so the declaration does not reach a realm that already exists; `false` is also Keycloak's default.
If that ever needs changing, it is a decision about succession, not a realm preference.

## Upgrading a realm across 26.8

Keycloak 26.8 moved email-domain routing off the identity provider and onto the Organization's domains ([[docs/adr/0056-email-domain-routing-lives-on-the-keycloak-organization.md]]).
The backend and Keycloak have to cross that version together: a connection saved while only one of them has can lose its routing.
Keycloak's own migration moves each provider's `kc.org.domain` onto its domain.
Once both run the new version, press Verify on every enabled connection: it names any connection whose domain does not route to its provider, and saving that connection again rewrites its routing.

## The extension jar

`backend/keycloak/extension/` is a separate Maven module, `axonia-keycloak-linking`, compiled against
Keycloak's server SPI rather than against anything in this repository's own backend. It has to be
separate: the SPI it implements only exists inside a running Keycloak process, and the backend
application must never depend on it. Its providers today are two first-broker-login authenticators,
`axonia-sibling-link` and `axonia-succession-link` - see `configure-first-broker-login.sh`'s header
for what they do and why they run as authenticators rather than as backend code - the
`axonia-identity-cookie` cookie provider described under "Keycloak's own sign-in cookie" below, and
the connection import described next.

### What a company connection writes onto an account

An address asserted by a company connection is stored only when its domain is a proven domain of that connection's Organization.
A domain proven by a DNS record counts for every connection of the Organization, and Keycloak shows it as `verified`.
A domain vouched for by a directory sign-in counts for the connection that vouched for it, and Keycloak shows it as not verified and routed to that connection's provider.
Otherwise the person signs in without an address on the account, and the account's username is the connection's alias and a digest of the upstream subject.
The link between an account and its provider is named after the address the connection asserted last.
The next sign-in after the domain is proven stores the address and adds the person to the connection's Organization at Keycloak.
An address the account got from anywhere else stays as it is.
When another account holds the address, and the earlier account has no other way in, no credential and the stamp of a new account, that earlier account is removed and the sign-in reaches Keycloak's confirmation page for the account that holds the address.
Any other earlier account stays as it is and keeps its link.
Keycloak then logs a warning that names the provider, and counts it in `axonia.keycloak.accounts.kept.apart`.
A connection stamps an account it creates with the attribute `axonia.never-joined-an-organization`, and joining an Organization takes the stamp away for good.
An account without the stamp is never removed, which includes every account from before the stamp existed.
Nobody edits an address on Keycloak's own pages, and somebody arriving through an identity provider is asked for none.
An account is linked to a provider by signing in through it, for Google and GitHub as for a company connection.
The `idp_link` action does nothing, and neither the account API nor the older linking address offers a link.

Each group a company connection asserts is stored in the `groups` user attribute as `alias:group`.
A sign-in replaces the groups of its own connection, whichever of the connection's aliases stored them, and keeps every other connection's.
The backend keeps the groups of the current Organization's connections and drops the alias, so a role binding names the plain group.

The rules live in `dev.axonia.keycloak.assertion`.
They take the place of Keycloak's own providers under the same ids: `oidc`, `saml`, `google` and `github`, the attribute importers of the first two, the `declarative-user-profile` provider and the `idp_link` required action.
The `oidc` and `saml` providers apply the rules themselves, so they hold for a provider with no importer and for one whose importers are of an earlier version.
No realm setting selects them, so the image alone brings them into force.

The address and groups importers of a connection carry sync mode `IMPORT`.
Verify names an importer that is set up differently, and saving the connection rewrites it.
A connection's provider is created disabled and enabled once everything it needs is written.
Verify names a provider that is disabled, and saving the connection's sign-in settings enables it.

Deploy the Keycloak image before the backend.
With the new image and an old backend, people sign in under the rules above, and the groups their company asserts count for nothing until the backend is there.
With a new backend and an old image, people sign in under the old image's rules, and those groups count for nothing until the image is there and the person has signed in again.
In either order a group counts from the first sign-in after both are deployed.

#### Google and GitHub

An address is taken over only when the provider states that it is verified.
For Google that is `email_verified`.
For GitHub it is the list at `/user/emails`: the address on the profile when it is verified there, else the primary one when that is verified, else none.
When GitHub does not answer the list, the person signs in without an address and Keycloak logs a warning.
An account without an address takes the verified one at a later sign-in, unless another account holds it.
A new account is named `provider.id`, such as `github.583231`, and existing accounts keep their usernames, addresses and links.

#### Which domains an Organization holds

The claims and routes in the backend's database decide.
A change marks its domains in `email_domain_settlement`, the backend writes them to Keycloak after the commit, and a sweep every five minutes repeats what is still marked.
Settling removes a provider only when a write to a connection may have created it and was not committed.
A domain on a Keycloak Organization without a claim in axonia is logged and left in place, and counts as proven for the connections of that Organization.
The first run after V161 settles every claimed domain once, so a domain whose claim is not verified loses its routing then.
This lists the domains Keycloak holds, to compare with the verified rows of `sso_email_domain_claim`:

```sql
SELECT o.alias AS organization, d.name AS domain, d.verified
  FROM org_domain d
  JOIN org o ON o.id = d.org_id
 WHERE d.name NOT LIKE '%.hub.invalid'
 ORDER BY 1, 2;
```

The Dockerfile builds it, in a `maven:3.9.16-eclipse-temurin-21` stage, and copies the resulting
`axonia-keycloak-linking.jar` into `/opt/keycloak/providers/` before `kc.sh build` runs, so the image
is reproducible from this repository alone and a deploy can never ship without a jar somebody forgot
to build. `compose.yaml` mounts the same jar, built locally by `cd backend/keycloak/extension && mvn
package`, into the local stack's Keycloak container for the same reason.

**A Keycloak version bump is not just the Dockerfile's `FROM` tag.** The extension is compiled
against `keycloak-server-spi`, and a jar built against a different minor than the server it loads into
fails at class-load time inside a running Keycloak, not at build time here - the same silent-drift
failure mode `KeycloakVersionPinTest` exists to close for every other place the image is named. Its
`theExtensionCompilesAgainstTheImageProductionRuns` test pins `backend/keycloak/extension/pom.xml`'s
`<keycloak.version>` to equal the Dockerfile's tag, so a bump that forgets this file fails the gate
before it ever reaches a running server.

## What each `realm-management` role on `axonia-svc` is for

`manage-realm` was dropped in roadmap 0072.
It is the whole realm, authentication flows and required actions and every client's secret included, held for work that only ever touches organizations, users and identity providers.
26.7 is the first Keycloak with organization roles narrow enough to replace it, which is why this could not be done sooner.

| Role | Covers |
| --- | --- |
| `query-groups` | nothing calls for it by itself; `view-users` includes it |
| `view-users` | user lookup by id, the realm's user list, federated identities, `GET /users/profile` |
| `manage-users` | user delete, session list, delete and logout-all |
| `manage-identity-providers` | broker instances and their mappers |
| `manage-organizations` | organization create and update, domains, members, identity-provider links |
| `view-organizations` | organization read, and a member's own organizations |
| `query-organizations` | organization lookup by alias |

`view-realm` is deliberately absent.
`GET /admin/realms/{realm}/users/profile` reads like realm configuration and the documented role matrix does not settle it, but measured against a running 26.7.3 with a service account holding exactly the seven roles above it answers 200.
Every other route the backend calls was measured the same way in the same sitting, writes included.

Nothing in the build could catch this set being wrong before 26.7, because `manage-realm` covered every one of them.
It can now: the integration suite drives the production adapters as this exact service account, out of `axonia-dev-realm.json`, against a real Keycloak.

A realm that still grants `manage-realm` predates 26.7, and needs these seven roles granted before that one is dropped: the realm import is skip-if-exists, so editing the file changes nothing in a realm that exists.

## Staying signed in

Keycloak's stock session settings expire a login in 30 minutes idle / 10 hours maximum, which forces a fresh login roughly once a day.
Both realm files therefore set `ssoSessionIdleTimeout` to 60 days and `ssoSessionMaxLifespan` to 365.

The two fields do different jobs, and giving them the same value is a trap worth naming.
`ssoSessionIdleTimeout` **slides**: every renewal issues a fresh refresh token stamped 60 days ahead again, so it only ever expires somebody who stayed away that long.
`ssoSessionMaxLifespan` is an **absolute ceiling** measured from the moment the session was created, and no amount of activity extends it.
Set to 60 days alongside the idle timeout it would have quietly cancelled the sliding window: a member who opened axonia every single day would still have been signed out on day 60.
A year is long enough to be invisible in use and short enough that a session cannot outlive an employment.

Neither number can be turned off. A timeout of `0` is not "forever" and not "immediately": Keycloak falls back to its own default, so a realm with `ssoSessionMaxLifespan` of 0 hands out a ten-hour session.

What the app actually reads is the refresh token beside the session, which Keycloak stamps with the idle timeout.
While that token is alive the session renews in place and the member never sees a login form, so this one realm setting is the whole of "stay signed in", and it survives quitting the browser.

### Where that refresh token lives

**Not in the browser.** The refresh token never reaches it.

`edge/src/auth.ts` is the OAuth client: the Cloudflare Worker performs the code exchange, and hands the browser a cookie holding the refresh token sealed with AES-GCM under a key only the Worker has.
The SPA keeps a short-lived access token in memory and asks `/auth/refresh` for a new one when it lapses.
An earlier design put a sixty-day refresh token in `localStorage`, where anything achieving script execution on the origin could read it, and the strict CSP was the only thing in front of it.

Two consequences show up in this directory:

- **`axonia-frontend` is a confidential client.** The exchange happens on a server now, so there is somewhere to keep a secret, and that secret is what makes a refresh token obtained by any means useless on its own: the token endpoint refuses it without client authentication. Its redirect URI is `/auth/callback` alone rather than the whole origin, and `webOrigins` is empty, because the browser no longer calls Keycloak at all.
- **Rotation is on.** `revokeRefreshToken` is `true` with `refreshTokenMaxReuse` of `1`. Off is Keycloak's default and means a spent refresh token still works, so a stolen copy runs alongside the real one unnoticed. Zero reuse is real family revocation and too sharp: two tabs can renew in the same instant, and the browser's cross-tab lock plus the shared cookie make that rare rather than impossible. One permitted reuse absorbs the race and still catches a token replayed a second time.

The cookie is `__Host-axonia-session`: `HttpOnly`, `Secure`, `SameSite=Lax`, with a `Max-Age` re-stamped on every rotation so it slides exactly as the Keycloak session does.
The `__Host-` prefix is browser-enforced, and what earns it here is that it forbids a `Domain` attribute: without it, anything able to write a cookie on a sibling of the apex could set one this Worker would read as its own session.

`SESSION_COOKIE_KEY` seals it. Rotating that key signs everybody out, because a cookie sealed under the old key no longer opens - blunt, but a genuine "end every session everywhere" lever.

The decision is [[docs/adr/0036-the-edge-is-the-oauth-client]], and this is what it does not fix: a successful XSS can still call `/auth/refresh` and mint an access token while the page is open. What it cannot do is carry a sixty-day credential away.

### Why the plain timeouts, and not remember-me

Keycloak has a second pair of timeouts that apply only when a session was created with the "Remember me" box ticked, and `rememberMe` is deliberately **off** so that pair never comes into play.

The box is read by exactly one authenticator in the whole server, `UsernamePasswordForm`.
A member arriving through Google, GitHub or their employer's identity provider never passes through it, so no remember-me setting could ever reach them: they were left on the stock 30 minutes no matter what the realm declared.
A checkbox that quietly sorts members into two session lengths on the basis of which login button they pressed is not a choice anybody made, so there is no checkbox.

This is also why the login theme forks no templates.
Its earlier `login.ftl` and `login-username.ftl` forks existed only to tick that box, and both are gone; the theme is CSS, fonts and a logo, and every template comes from `keycloak.v2`.
That removes a version-pinned copy that had to be re-taken and re-patched on every Keycloak upgrade.

Two tests cover this, and neither can stand in for the other:

- `RealmSessionPolicyTest` pins the fields in both realm files, including that `rememberMe` is off and that the dead remember-me timeouts are not carried alongside the live ones, where they would read like the values in force.
- `SessionLifetimeTest` signs in against a real Keycloak and reads the lifetime off the refresh token the browser would keep. `BrokerLoginIntegrationTest` asserts the same for a login brokered through an identity provider, which is the half that a checkbox could never have covered.

A realm can declare sixty days and still hand out a thirty-minute token, so the realm test alone proves nothing.
That is not hypothetical: it is exactly what shipped while the lifetime hung on the checkbox.

### Keycloak's own sign-in cookie

The refresh token is not the only thing that has to survive a browser restart.
Keycloak keeps its own sign-in in the `KEYCLOAK_IDENTITY` cookie, and gives that cookie a lifetime only for a remember-me session: otherwise it is a browser-session cookie, deleted on quit.
With remember-me off, a member who restarted the browser stayed signed in to axonia but was no longer signed in to Keycloak.
Nothing shows it until something passes back through Keycloak's authorize endpoint, and entering another organization always does, because a refresh can narrow a token's scope but never add `organization:<alias>`.
That switch then landed on a login form instead of going straight through.

The extension's `PersistentIdentityCookieProvider` closes the gap.
It takes over Keycloak's cookie provider (a positive `order()` outranks the built-in one, so no server option has to name it) and gives `KEYCLOAK_IDENTITY` the realm's `ssoSessionMaxLifespan`, the ceiling Keycloak already stamps into the cookie's own token and onto `KEYCLOAK_SESSION`.
Whether the session behind it is alive stays Keycloak's server-side decision; the cookie only stops a restart from throwing a live session away.
It works the same for every login path, password and brokered alike, which is what remember-me could never do.

It applies only to the realms `KC_SPI_COOKIE__AXONIA_IDENTITY_COOKIE__REALMS` names: `axonia` in the `Dockerfile`, `axonia-dev` in `compose.yaml` and `SharedKeycloak`.
`master` is left out on purpose and keeps a sign-in that ends when the browser does.
One side effect is accepted rather than worked around: an administrator using the admin console's own "Impersonate" on a member of a named realm now keeps that member's Keycloak sign-in for the realm's full lifespan in their browser, not until it closes.
axonia never goes through that endpoint, so this is reachable only by hand from the console.
The cookie SPI is internal, and Keycloak logs `KC-SERVICES0047` for it at build exactly as it does for the two authenticators, so a Keycloak upgrade must keep `SessionLifetimeTest.keepsKeycloaksOwnSignInAcrossABrowserRestart` and its brokered twin green.
`RealmSessionPolicyTest` pins the option to the realm names, since an empty list loads the provider and changes nothing.

The provider ships in the image, so a deploy is all it takes and no realm script is owed.
A session that already exists keeps its browser-session cookie until the member next signs in through Keycloak; any authorize round trip, an organization switch included, re-issues the cookie with its new lifetime.

### Realms that already exist

The realm import is skip-if-exists, so nothing in these files reaches a realm that is already running.
Sessions already open keep the lifetimes they were created under.

**The web client needs its own run**, which gives it its secret, its redirect URI and refresh token rotation:

```bash
KC_BASE_URL=https://<keycloak-host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
  KC_WEB_CLIENT_SECRET=<secret> APP_ORIGIN=https://axonia.dev \
  backend/keycloak/configure-web-client.sh axonia
```

`KC_WEB_CLIENT_SECRET` must be the same value as the Worker's `OIDC_CLIENT_SECRET`, or every sign-in fails at the token exchange with an error naming neither of them.
**Set the Worker first, then the realm**, and keep the two in one sitting: between them, sign-in is down.
That order is not a preference.
Keycloak ignores a `client_secret` sent to a still-public client, so a Worker holding the secret before the realm is flipped keeps working; flip the realm first and every sign-in fails until the Worker catches up.

```bash
cd edge && wrangler secret put OIDC_CLIENT_SECRET
```

`APP_ORIGIN` takes several origins separated by spaces, which is how the dev realm admits both `localhost:3000` and the Cloudflare tunnel.
It defaults to `https://axonia.dev`.

The Worker also needs `SESSION_COOKIE_KEY`, which is separate and is never shared with Keycloak:

```bash
cd edge && openssl rand -base64 32 | tr '+/' '-_' | tr -d '=' | wrangler secret put SESSION_COOKIE_KEY
```

## Proving a customer owns the Entra directory it names

`sso_connection.aad_tenant_id` decides which Microsoft directory every Graph call reads, and axonia's app registration is multi-tenant, so that value is a capability rather than a description.
An administrator typing it proves nothing, so Graph reads stay off until `EntraTenantProof` has seen somebody Microsoft authenticated at that directory sign in through that very connection.

**OIDC only.** Keycloak validates a SAML assertion against a signing certificate taken from the metadata XML the administrator pasted, so a directory id riding on one is that administrator asserting their own claim a second time, not Microsoft confirming it.
An Entra SAML connection therefore gets no directory-id importer and can never be proved.
It keeps authenticating, importing names, email and group membership exactly as before, and loses only Graph group discovery and avatar photo sync.
Giving SAML a usable proof means taking its signing certificate from Entra's published federation metadata over HTTPS instead of from the paste, which is a change to how SAML connections are configured.

Three pieces carry the directory id on an OIDC connection, and all three must be in place or nothing is ever proved:

1. the `entra-tid-importer` broker mapper on the customer's identity provider, which axonia reconciles itself on every connection upsert;
2. the `entra_tid` declarative user-profile attribute, without which Keycloak discards that import silently;
3. the `entra-tid` protocol mapper on `axonia-frontend`, which puts the attribute into the access token.

A realm created from this export has 2 and 3 already, and `configure-entra-tid.sh` gives them to a realm that predates them.

An Entra OIDC connection created before piece 1 existed picks it up the next time it is saved, so open and save each one once.
Until a member of that directory then signs in, group discovery and avatar photo sync return nothing for that connection, which is the safe direction: an unproved directory is one nobody has shown the Organization owns.

## What is deliberately NOT in `axonia-realm.json`

- **No human users.** The `users` array holds exactly one entry: the `service-account-axonia-svc`
  service account, needed so the `axonia-svc` client can call the Admin API. No seeded test users,
  no human accounts, no default passwords, ever.
- **No committed `axonia-svc` client secret.** The `axonia-svc` client (confidential, service-account
  enabled) is declared directly in this file, the same way the frontend's public client is, so the
  backend has an Admin API identity from the very first import. Its `secret` field is
  `${AXONIA_IDP_KEYCLOAK_CLIENT_SECRET}`, an import-time-only placeholder resolved from the Keycloak
  process's environment (see above); the literal secret value is never committed.
- **No social IdP secrets.** `google`/`github` client secrets are `${GOOGLE_AXONIA_CLIENT_ID}`-style
  placeholders resolved from the Keycloak process's environment at import time, exactly as
  `compose.yaml` already does for the dev realm.
- **No group.** A group counts only in the Organization whose own connection asserted it, so a group of
  the realm itself grants nothing. Enterprise administrators get their roles from per-Organization
  group bindings created at provisioning time (ADR-0012), not from a realm-shipped group.

  A deletion from a realm file needs an Admin API script exactly as much as an addition does, because
  the import is skip-if-exists, and no gate catches either.

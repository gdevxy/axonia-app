# Keycloak configuration for cross-Organization switching

This runbook documents the **Keycloak realm configuration** the backend assumes for
cross-Organization identity and switching. The backend code (the `OrganizationMembershipSource`
port, `GET /me/organizations`, and the Phase-1 signed-`org`-claim RLS model) is gate-tested;
the realm config below is operational and is **not** applied by the backend. See
[[backend/docs/adr/0002-cross-organization-identity-and-token-scoped-switching.md]] for the
decision and open questions.

## Model

- One realm. One human = **one Keycloak user (`sub`)**, a member of **N Keycloak
  Organizations** (Keycloak 26+ Organizations feature).
- The signed access token carries a single **`org` claim** = the active Organization id (the
  value axonia uses as the RLS key `app.current_org`).
- Switching = re-issuing the token scoped to a different Organization the user is a member of.

## Required realm configuration

1. **Organizations feature enabled** (KC 26+). One Keycloak Organization maps 1:1 to one
   axonia Organization. `KeycloakIdentityBrokerAdapter.createOrganization` creates the KC org
   with `name = <axonia organization id>`.

2. **The active-Organization claim (resolved — verified against KC 26.3).** A client requests
   the scope **`organization:<alias>`** to scope its token to one Organization. The realm
   export carries an `oidc-organization-membership-mapper` on the `axonia-frontend` client
   configured with `claim.name=org`, `multivalued=false`, which then emits a **flat string**
   `org` claim equal to that alias — exactly the RLS key the read seams already expect
   (backend `CurrentToken.organization()`, frontend `auth/active-organization.ts`). Verified:

   ```
   scope=openid organization:acme     → "org": "acme"
   scope=openid organization:default  → "org": "default"
   scope=openid          (no org)     → no org claim (fail-closed; DEV falls back to "default")
   ```

   Note: the *generic* `organization` scope (no `:alias`) emits nothing — an Organization must
   be named. The **alias** is the value the backend maps onto the axonia organization id, so
   seeding the KC Organization aliases equal to the axonia ids (`default`, `acme`) keeps both
   sides aligned, and resolves the earlier alias-vs-name question:
   `OrganizationMembershipSource` reads the alias.

3. **A `groups` mapper** that puts the `groups` user attribute into the token.
   Each entry reads `alias:group`, where the alias names the connection that asserted the group.
   The backend keeps the entries of the active Organization's own connections and drops the alias, so the token needs no scoping per Organization.

4. **Same-authentication-type constraint:** members spanning multiple Organizations must
   resolve to the same Keycloak user. Do **not** enable cross-IdP account-linking by email.

5. **Service account** for the admin client (`axonia.idp.keycloak.client-id` /
   `client-secret`): grant `realm-management` roles **`view-users`** and the
   organization-read permission, so
   `GET /admin/realms/{realm}/organizations/members/{memberId}/organizations` succeeds (the
   KC 26 endpoint backing `OrganizationMembershipSource` — note it is under `/organizations`,
   not `/users`). This is in addition to the `query-groups` / `view-users` already required
   for IdP group discovery — see `local_idp.md`.

## Local dev wiring

The realm export enables Organizations but seeds no memberships (org-member import is
version-fragile, and a bad block would break the whole realm import). Wire membership on
demand instead, after Keycloak is up:

```bash
backend/keycloak/seed-org-memberships.sh
```

It creates the `default` and `acme` Keycloak Organizations and makes **alice a member of
both** (bob/carol → `default`, dave → `acme`) over the Admin REST API. `GET /me/organizations`
then returns both for alice, so the frontend switcher renders a real choice. Idempotent and
safe to re-run.

The active-Organization claim (item 2) is wired by the committed realm mapper, so the switch
is now end-to-end. After editing the realm export, recreate the Keycloak container so the new
mapper imports (see `local_idp.md` → Realm changes). **Re-running `seed-org-memberships.sh`
after a container recreate is also required** — the Organizations/memberships live in
Keycloak's store, not the realm export, so a fresh import starts empty.

## Switching flow (frontend + Keycloak — Phase 4)

- **Login:** the SPA requests `scope = "openid profile email organization:<active>"`, where
  `<active>` is the Organization the caller last switched into (persisted in localStorage),
  defaulting to `default`. So the initial token is already scoped — its `org` claim is
  `<active>` if the caller is a member, otherwise Keycloak drops the unmatched org scope and
  the token carries no `org` claim (DEV falls back to `default`; prod refuses it). Prod still
  needs a smarter initial choice than the `default` literal, but that is the only piece left.
- **List:** the frontend calls `GET /me/organizations` to render the switcher.
- **Switch:** selecting an Organization persists it, then re-authorizes at Keycloak's
  **authorize endpoint** (`signinRedirect`) with `scope = "openid profile email
  organization:<alias>"`. The redirect — *not* a silent refresh — is essential: a refresh
  grant can only **narrow** scope, so it can never add an `organization:<alias>` that login
  did not grant (verified: refreshing with the org scope returns the base scope and no `org`
  claim). With the active Keycloak session the redirect is seamless (no re-prompt); Keycloak
  re-issues a token whose flat `org` claim is the alias, the app reloads, and because the
  chosen Organization is now in the startup scope, automatic silent renew keeps it instead of
  narrowing it away.

## What the backend does and does not do

- **Does:** validate the signed `org` claim (Phase-1 RLS), and list switch candidates via
  `/me/organizations` (a live Keycloak read, `sub`-only auth, no RLS coupling).
- **Does not:** mint or re-scope tokens (that is Keycloak), and does not store membership
  (that is Keycloak; `identity_user` is only the downstream per-Org directory profile,
  JIT/SCIM-synced).

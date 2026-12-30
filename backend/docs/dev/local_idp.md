# Local identity provider (Keycloak)

> Part of [[backend]]

The backend is a stateless OAuth2 resource server: every `/axonia/**` request must
carry a Bearer JWT issued by the `axonia-dev` Keycloak realm. For local dev,
`compose.yaml` runs Keycloak on **http://localhost:8081** and imports the committed
realm export `backend/keycloak/axonia-dev-realm.json` - reproducible, no click-ops.
`./mvnw -pl cloud -am spring-boot:run -Dspring-boot.run.profiles=DEV` starts it via Spring Boot's docker-compose support (issuer configured in `application-DEV.properties`).

## Bringing the stack up (the two steps compose cannot do for you)

**Build the linking extension before the container starts.** `compose.yaml` bind-mounts
`keycloak/extension/target/axonia-keycloak-linking.jar`, and Docker creates a *directory*
at that path when the jar is absent. Keycloak loads that as nothing at all and reports it
as nothing at all: the stack comes up green running a pre-0074 Keycloak with no
`axonia-sibling-link` provider, so a brokered second alias silently creates a second
person exactly as it did before roadmap 0074.

```bash
cd backend/keycloak/extension && mvn package
```

**Install the first-broker-login flow after Keycloak is up.** The jar only puts the
authenticator on the provider path; nothing runs it until a flow names it and the realm is
bound to that flow, and the realm import cannot declare either: registering the
authenticator is a property of the image, not of any realm.

```bash
KC_BASE_URL=http://localhost:8081 backend/keycloak/configure-first-broker-login.sh axonia-dev
```

`KC_ADMIN_USER` / `KC_ADMIN_PASS` default to `admin` / `admin`, which is what the local
stack uses. The script is safe to re-run and reads the flow back before reporting success.
It targets `axonia-dev` only because that is the realm the product's own connections live
in; `customer-acme` plays the customer's upstream IdP and keeps the built-in flow.

## Seeded users

| username | password | tenant | display name | groups |
|----------|----------|---------|----------------|--------|
| alice | password | default | Alice Anderson | axonia-org-admins |
| bob | password | default | Bob Brandt | - |
| carol | password | default | Carol Chen | - |
| dave | password | acme | Dave Diaz | - |

User ids (the JWT `sub`) are pinned UUIDs (`1111…` alice, `2222…` bob, `3333…` carol,
`4444…` dave) so the DEV-profile seed data (`db/devseed/R__dev_seed.sql`) can attribute
memberships, artifacts, and likes to them. dave lives in the second tenant `acme` to
exercise the `tenant` claim seam.

Only alice (tenant `default`) and dave (tenant `acme`) get a seeded `identity_user` row.
bob and carol are provisioned over the real SCIM endpoint instead - see
[Cross-team reach](#cross-team-reach-community-health) - so until that script runs and
they log in once, they have no profile row (their memberships/artifacts still resolve by
`sub`).

## Groups and Tenant Owner

The realm declares one group: **`axonia-org-admins`**. Alice is a member; bob, carol, and
dave are not. The access token carries a `groups` claim (plain names, no leading `/`) via
the `oidc-group-membership-mapper` on the `axonia-frontend` client.

The V31 Flyway migration seeds the binding `GROUP axonia-org-admins → Tenant Owner` for
the `default` tenant. Because alice's token includes `groups: ["axonia-org-admins"]` and
`tenant: "default"`, she resolves to **Tenant Owner** in the backend and can administer
Kinds and Library Types. Bob, carol (same tenant, no group), and dave (different tenant)
do not.

## The `axonia-svc` service account

Several backend adapters call the Keycloak Admin API through `keycloakAdminRestClient`,
which authenticates with the client-credentials grant and keeps the token until a minute before it expires,
using the committed confidential client **`axonia-svc`** (`serviceAccountsEnabled`, secret
`s3cr3t`), whose service account holds the `realm-management` roles `query-groups` +
`view-users`. `view-users` is what reads a person's account, sessions and federated
identities. Those reads are **never on the auth path** - access decisions always come from
the JWT `groups` claim.

The **Group access** page does NOT list this realm's groups, and no longer lists any:
axonia's realm is a deployment-level coordinate shared by every tenant, never a customer's
directory, so it has nothing to suggest. The page falls back to direct value entry, which
[[docs/adr/0013-group-bindings-authored-by-value-directory-enumeration-optional]] makes the
baseline. Locally that means the `axonia-org-admins` binding above is bound by typing the
name, not by picking it. The page is not offered at all in a hub organization.

The same service account maintains the Organizations and the accounts, so its role set covers
that too: `manage-users` to end a person's sessions and to delete an account, and
`manage-organizations` / `view-organizations` / `query-organizations` for the Organizations
endpoints (`KeycloakHubOrganizationsAdapter`). It used to be `manage-realm` for that
last part, which is the whole realm held for work that only touches organizations; roadmap 0072
dropped it once Keycloak 26.7 shipped organization roles narrow enough to replace it. Do not
grant it back - `backend/keycloak/README.md` carries the full role table and what each one is
for.
Grant these in the realm JSON, not at runtime through the Admin API: a role granted by hand
is gone the next time someone recreates the container, and a dev realm that needs manual
repair is not reproducible.

The backend reads the client id/secret from the environment (never committed); set them
to match the realm before running the app with the DEV profile:

```bash
export AXONIA_IDP_KEYCLOAK_CLIENT_ID=axonia-svc
export AXONIA_IDP_KEYCLOAK_CLIENT_SECRET=s3cr3t
```

If these are unset, the token request fails with `401 invalid_client`, and every flow that
depends on this service account - creating a hub, joining one, listing the signed-in
sessions - fails with it. After editing
the realm to add/rotate this client you must recreate the Keycloak container (see [Realm
changes](#realm-changes)) - import only runs for a realm Keycloak does not already have.

## Cross-team reach (community health)

Community-health **cross-team reach** counts the distinct org-units (business_unit ⊃
department ⊃ team) among a community's contributors. Those labels are NOT read from
Keycloak - they come from the `identity_user` org-unit columns, written only by SCIM
provisioning (the enterprise extension: `organization → business_unit`,
`division → department`, `department → team`). A Keycloak group or Organization does not
feed this dial. With no synced units the dial reads "unavailable" rather than "0 teams".

To light it up locally, run the helper after the app (DEV profile) and Keycloak are up:

```bash
backend/keycloak/seed-scim-org-units.sh
```

It logs in as alice (Tenant Owner), mints a SCIM token via `POST /axonia/scim-tokens`,
then provisions bob and carol over the real `/scim/v2/Users` endpoint with distinct teams
(`Engineering / Platform / Build & CI` and `Engineering / Reliability / Incident
Response`). SCIM creates them sub-less; **log in once as bob and carol** afterward so their
`sub` attaches by email (`findActiveSublessByEmail` + `attachSub`) - reach keys
contributors by `sub`, so it only counts them once attached.

The Platform Guild community (tenant `default`, contributors bob + carol) then reports
**1 business unit, 2 departments, 2 teams**. Tenant `acme` (dave) is left unsynced on
purpose, so its dial stays "unavailable" - the side-by-side contrast. Re-running the
script is safe (it PATCHes existing users); a fresh DB (`docker volume rm
backend_postgres_data`) plus a re-run resets everything.

## Cross-Organization membership (the switcher)

Distinct from cross-team reach above: that seeds **org-units** (business unit ⊃ department ⊃
team) onto profiles for the health dial; this seeds **Keycloak Organization membership** so a
person can belong to - and switch between - more than one Organization. They are orthogonal
(one is a profile attribute synced over SCIM; the other is identity-provider membership), so
both scripts stay.

The realm export enables Organizations (`organizationsEnabled: true`) but seeds no
memberships. Wire them after Keycloak is up:

```bash
backend/keycloak/seed-org-memberships.sh
```

**This script is required to reach any admin page, not just to exercise the switcher.**
Without it the realm has no Organizations at all, so a token carries no `org` claim.
The Cloud's root redirect (`CloudRootRedirect`, `frontend/src/cloud/organization-gates.tsx`) then sends every user to the Discover lobby, and the Organization tab that holds Users, Roles, Login methods and Directory sync never renders, because there is no active Organization to administer.

The backend hides this rather than surfacing it. `axonia.organization.allow-default-fallback=true`
(`application-DEV.properties`) resolves an org-less token to `default` anyway, so
`GET /axonia/access/me` returns the full permission set and `GET /axonia/organizations/current`
returns a healthy ENTERPRISE organization while the UI still shows nothing. Symptom to
recognise: **signed in as alice, stuck on `/discover`, no Organization tab, but the API says
she has `sso:write`.** The fix is running this script, not debugging permissions.

It creates the `default` and `acme` Keycloak Organizations and makes **alice a member of
both** (bob/carol → `default`, dave → `acme`) over the Admin REST API (authenticating as the
bootstrap admin `admin`/`admin`). Log in as alice and open the Organization switcher: it calls
`GET /me/organizations` and lists both. Her active Organization stays `default` - where the
DEV seed data lives - so the app keeps working; `acme` is the second membership to switch into.

The switcher **lists** memberships today. Making a selection actually re-scope the token (the
silent OIDC re-scope that swaps the active-Organization claim) is the remaining live-Keycloak
spike - see [[keycloak_org_switching]]. Idempotent; safe to re-run.

## Outbound mail (Resend) and why it is production-only

The production realm (`backend/keycloak/axonia-realm.json`) sends mail through **Resend**
over SMTP: `smtp.resend.com:2587` with STARTTLS, username `resend`, from
`noreply@axonia.dev`, reply-to `support@axonia.dev`.
Port **2587**, not the standard **587**: the production host (Railway) drops outbound
connections on 25/465/587, so a send to `:587` hangs until a connect timeout with no auth
attempt. Resend publishes the same submission endpoint on 2587 (STARTTLS) and 2465
(implicit TLS) for exactly this case. 2587 pairs with `starttls`; 2465 (like 465) would
need `ssl` instead, and mixing the two silently fails to connect.

Keycloak sends realm mail itself, so the backend holds no part of it.
No flow of the product asks it to send any today: the realm offers no password reset, and
nothing creates an account that still needs a password.

The API key is never committed: the realm export holds a `${SMTP_PASSWORD}` placeholder.
**`SMTP_PASSWORD` must exist on the Keycloak service before the realm is first imported.**
Realm `${VAR}` substitution happens only at first import and the import strategy is
skip-if-exists, so a key added afterwards changes nothing: the realm keeps an empty SMTP
password and every mail fails silently.

To change SMTP on a realm that **already exists** - after a Resend key rotation, say - set it
in **Realm settings -> Email** on that realm. `configure-smtp.sh` used to do this over the
Admin API; every environment has taken it, so it was deleted with the other spent one-shots.

Two things that script got right and a console edit can still get wrong: the password field
must hold the key alone (a pasted pair of surrounding quotes becomes part of it, and Keycloak
reports that as a connect failure, not an auth one), and the port decides the TLS mode -
`465` is `ssl`, anything else including axonia's `2587` is `starttls`. Changing one without
the other configures a pairing that never connects.

Domain authentication is a separate, one-time step in Resend: SPF, DKIM and DMARC must
all be verified for `axonia.dev`.
A mail landing in spam looks to its reader like axonia failing.

## Local outbound mail (Mailpit)

Local development has its own SMTP, and it is deliberately not Resend.
`compose.yaml` runs **Mailpit**, a throwaway mail catcher that accepts every message and
relays none of them onward, and `axonia-dev-realm.json` points its `smtpServer` block at
`mailpit:1025` over the compose network (the service name, not `localhost`: Keycloak dials
it from inside the network, where `localhost` is Keycloak's own container).
No auth, no TLS, no credentials, so nothing here is a secret and nothing here is committed
as one.

Read captured mail in the Mailpit web UI at **http://localhost:8025**.
A mail shows up there within a second, whoever sent it.

**Local mail never leaves the machine.** Mailpit is the final destination, not a relay, so
a mistyped address in a local run cannot deliver to a real mailbox. That property is the
reason local does not simply point at production's Resend: a stray local send would post
from `axonia.dev` and put bounces against the sending reputation that
real mail depends on. The `from` address is `noreply@axonia.local` precisely so
a message that somehow escapes is obviously local and never mistaken for a real one.

Production is unchanged: `axonia-realm.json` keeps Resend, and it should. Mailpit belongs
to the local stack only.

**The backend sends through the same Mailpit**, not only the identity provider.
Support reports ([[docs/product/support.md]]) leave over SMTP too, so a report filed locally lands in the same inbox at http://localhost:8025 and the
whole channel can be walked on a laptop with no vendor credential present.
The backend runs on the host rather than inside the compose network, so the Cloud's
`spring.mail.host` (in `backend/cloud/src/main/resources/application.properties`) is
`localhost` where the realm's is `mailpit`; both reach the same container through the
published port. A Self-hosted run reads no `spring.mail.*`: its mail server is set on the
organization Notifications page, with Mailpit at host `localhost`, port 1025, security None. See [[docs/adr/0024-one-smtp-transport-for-every-message-axonia-sends.md]].

## How to act as two users at once

Log in as alice in one browser profile and bob in another (or use the Log out button
to switch). Each session carries its own token; likes, contributions, and memberships
attribute to distinct subjects.

## Realm changes

Edit `keycloak/axonia-dev-realm.json` and recreate the container
(`docker rm -f axonia-keycloak` and rerun the app) - Keycloak only imports a realm it
does not already have. Admin console: http://localhost:8081 (admin/admin).

## Stale dev data

Rows created before real auth reference the literal `dev-user`, which matches no
Keycloak `sub`. They are harmless (name resolution falls back to the raw id); for a
clean slate, drop the Postgres volume: `docker volume rm backend_postgres_data`.

## Two-realm SSO (local brokering)

`compose.yaml` also imports `backend/keycloak/customer-acme-realm.json`, a minimal
simulated customer IdP realm with user `erin@acme.example`. See
[[sso-local-verification]] for the step-by-step guide: how to wire `customer-acme` as a
brokered OIDC IdP in the axonia-dev admin console, authenticate as Erin, and confirm she
lands in tenant `acme`.

## Tests

The automated suite never starts Keycloak: controller tests forge tokens with
`spring-security-test`'s `jwt()` post-processor (see `ControllerTestSupport`), and the
single live-IdP path is `KeycloakSmokeTest`, which boots a throwaway Keycloak
Testcontainer importing this same realm file.

## Social login (Google/GitHub)

The realm export declares two realm-level social identity providers, aliases **`google`**
and **`github`**, each pointing `firstBrokerLoginFlowAlias` at Keycloak's default **`first
broker login`** flow - unchanged from stock. Per ADR-0002, cross-IdP account linking by
email is forbidden: the default flow *prompts* the user on an email collision with an
existing account, it never auto-links. Do not add an auto-link authenticator or a custom
flow on top of this.

Client credentials are **not committed**. The realm JSON holds `${GOOGLE_AXONIA_CLIENT_ID}` /
`${GOOGLE_AXONIA_CLIENT_SECRET}` / `${GITHUB_AXONIA_CLIENT_ID}` / `${GITHUB_AXONIA_CLIENT_SECRET}` placeholders,
resolved from the environment at realm-import time. `compose.yaml` passes these through
with dev-placeholder defaults (`dev-google-client-id`, `dev-google-secret`,
`dev-github-client-id`, `dev-github-secret`) so a credential-less `docker compose up` still
boots cleanly - the login buttons render, but authentication fails upstream at
Google/GitHub until real OAuth apps are wired in:

```bash
export GOOGLE_AXONIA_CLIENT_ID=...
export GOOGLE_AXONIA_CLIENT_SECRET=...
export GITHUB_AXONIA_CLIENT_ID=...
export GITHUB_AXONIA_CLIENT_SECRET=...
```

To create the OAuth apps:

- **Google**: Google Cloud console → APIs & Services → Credentials → OAuth client ID (Web
  application).
- **GitHub**: GitHub → Settings → Developer settings → OAuth Apps → New OAuth App.

For both, set the authorization callback URL to:

```
http://localhost:8081/realms/axonia-dev/broker/{alias}/endpoint
```

substituting `{alias}` with `google` or `github`.

As with any realm edit, Keycloak only imports a realm it does not already have - after
setting the env vars (or editing the realm JSON), recreate the container:
`docker rm -f axonia-keycloak` and rerun the app with the DEV profile.

**Env-substitution outcome:** `${ENV_VAR}` placeholders in the realm export **do** resolve
at import time - verified by importing the realm into a throwaway container with
`GOOGLE_AXONIA_CLIENT_ID=verify-google-id` etc. set and reading back
`GET /admin/realms/axonia-dev/identity-provider/instances/google`, which reported
`config.clientId: "verify-google-id"` (not the literal placeholder string). No fallback to
literal dev placeholders in the JSON was needed; `KeycloakSmokeTest` and
`SsoBrokerIntegrationTest` stub the four vars to `"test"` on their Testcontainers
definitions so the realm import in those tests never sees an unresolved placeholder.

## Avatars (profile pictures)

The frontend shows the avatar address `/axonia/me` returns, minted when it is read from the key of the picture axonia stores: the member's own upload (`avatar_override_key`) if there is one, else the mirrored one (`avatar_media_key`).
The mirror is fed by the JWT `picture` claim: on login, `AvatarSyncService` fetches that URL server-side, at most once per 24 h per member, and stores the bytes; the claim's URL itself is never stored or served.
The full chain:

upstream IdP → broker "Attribute Importer" mapper → Keycloak user attribute
`picture` → client protocol mapper (attribute → `picture` claim) → JWT →
JIT upsert and mirror → `/axonia/me`.

The dev realm ships importers for both social brokers (`identityProviderMappers`
in `axonia-dev-realm.json`): Google userinfo `picture` and GitHub profile
`avatar_url` both land in the `picture` attribute with `syncMode: FORCE`, so a
changed picture propagates on the next login. alice has the attribute pinned in
the realm export so plain password logins also carry an avatar.

**A realm that has none of them:** create the same two mappers -
Identity providers → google / github → Mappers → *Attribute
Importer*; JSON field `picture` (Google) / `avatar_url` (GitHub) → user
attribute `picture`, sync mode FORCE. Enterprise OIDC connections created
through the SSO self-service flow get a `picture-importer` mapper automatically
(`KeycloakIdentityBrokerAdapter`); SAML connections don't (photo attributes are
not standardized). Entra never puts a usable picture in tokens - Teams/M365
photos are authenticated binary in Microsoft Graph, so axonia syncs them
server-side (roadmap 0023, shipped): on login, `AvatarSyncService` fetches the
photo via the client-credentials Graph access (`axonia.idp.entra.*`), stores it
in media storage under a fresh key, and records that key in `avatar_media_key`; the address is minted from the key when it is read.
Requires the `ProfilePhoto.Read.All` application permission (admin consent) on
the app registration, and an `sso_connection` row for the organization with
`provider=ENTRA`, created through the SSO self-service flow or enterprise
provisioning. Users need an `external_id` (SCIM-provisioned) to
be addressable in Graph; photo staleness is re-checked at most once per 24 h per
user.

## Login/account branding (Axonia theme)

The dev realm uses a custom Keycloak theme `axonia` (login, account, email)
at `backend/keycloak/themes/axonia/`, mounted into the container by
`compose.yaml` and selected via the realm's `loginTheme`/`accountTheme`/
`emailTheme`. It mirrors the frontend design system
(`frontend/src/styles/globals.css`): warm-pink primary, Inter/Space Grotesk
fonts, the axon logo, and OS-driven dark mode. To edit, change the CSS/assets
under the theme folder; `start-dev` disables theme caching so a browser reload
picks up changes (no container restart). The theme is dev-only today;
productionizing it is tracked in roadmap 0019.

The brand tokens are copied by hand into `login/resources/css/login.css`,
`account/resources/css/account.css`, and inline in `email/html/template.ftl`:
Keycloak themes cannot `@import` the frontend's `globals.css`, so a change to a
color, radius, or font token there must be propagated to all three by hand.

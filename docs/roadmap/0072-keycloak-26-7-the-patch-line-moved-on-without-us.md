# Roadmap: Keycloak 26.7, the patch line moved on without us

- **Status:** Shipped
- **Stakeholders:** DevOps (owner) · Leadership / Sponsor (secondary, the one who answers for security) · Member (indirect, the one locked out if a sign-in regression ships)
- **Theme:** Enterprise / platform
- **Date:** 2026-09-04
- **Context:** [[docs/adr/0010-production-deployment-topology.md]] (we accepted operating Keycloak ourselves, upgrades included)
- **Upstream:** [Keycloak 26.7.0 release notes](https://www.keycloak.org/docs/latest/release_notes/index.html#keycloak-26-7-0) · [Upgrading guide, 26.7.0 to 26.7.3](https://www.keycloak.org/docs/latest/upgrading/index.html)

## Problem / Opportunity

Every Keycloak this repository ran was pinned to a floating minor tag, `quay.io/keycloak/keycloak:26.6`, in the image, the local stack and the Testcontainers instance.
Keycloak patches only its newest minor, so such a tag stops moving the day the next minor ships, and security fixes stop arriving with nothing to show for it.

The opportunity is smaller than the problem but real.
26.7 ships the organization admin roles that let the backend's service account stop holding `manage-realm`, the widest grant Keycloak has, for work that only ever touches organizations.

## Why it matters

The security value is concrete: an identity provider has to be on a version that still receives fixes.
The operational value is that staying close to the newest minor is the cheapest position to be in; falling two behind turns the next upgrade into a two-step migration with a widening set of breaking changes to read.
The least-privilege change is a hardening with no user-visible effect, and the roles it needs did not exist before 26.7.

There is no product value here for a Member or a Leader.
The value is that nothing visible changes.

## Sketch

**Impact, from reading 26.7.0 through 26.7.3 against what axonia actually calls.**

| Change in 26.7.x | Touches axonia? | Why |
|---|---|---|
| Identity provider alias immutable after creation | No | The broker adapter creates with an explicit alias and only ever PUTs the same alias back |
| Organization member listing returns brief representations | No | The backend POSTs members and reads a user's organizations; it never lists an organization's members |
| Organization invitation filters, invite link removed from responses | No | Invitations are axonia-issued, Keycloak's are unused |
| Legacy client-initiated account linking off by default (26.7.1) | No | Not called; Entra Graph access uses client credentials, not brokered tokens |
| Admin API requires directly assigned admin roles (26.7.1) | No | `axonia-svc` holds its `realm-management` roles directly |
| Redirect URIs carrying OIDC parameters rejected (26.7.3) | No | Every registered redirect URI is a bare path |
| `view-system` role removed, bearer-only switch deprecated, X509 and Twitter changes | No | None configured |
| Self-registration now verifies email before the password step | No | `registrationAllowed` is false in every realm |
| Configure TOTP required action reordered after Verify Email | Watch | `configure-operators-realm.sh` sets the TOTP default; the reorder is a priority change, the script's assertions must still hold |
| FreeMarker defaults move to 2.3.32 | Watch | The email theme overrides one `template.ftl` using only `macro` and `nested`; the login theme overrides CSS only |
| Login theme action buttons laid out horizontally | Watch | `login.css` restyles the primary button and social buttons; a visual pass on the real sign-in page is owed |
| Default shutdown timeout grows from one to ten seconds | Watch | The platform's stop grace period must be at least that or the new default is meaningless |
| SHA-384 session cookies, longer generated secrets, 256-bit AES default, socket timeouts tied to transactions | Free | No configuration; existing realms keep their keys and secrets |
| `dynamic-scopes` renamed `parameterized-scopes` | No | Neither feature is enabled; `SharedKeycloak` enables `organization` only |

Nothing in the list is a code change.
The migration is the pin, the theme check, and the database.

**Rollout shape.**

- Pin the exact patch, `26.7.3`, in all four places, and stop floating on a minor tag.
  The Dockerfile's own comment says dev and prod must not drift, and a floating tag lets a developer's cached image lag the freshly pulled production one by several patches.
- Run the full backend gate on the new image first.
  `KeycloakSmokeTest`, `OperatorsRealmTest`, `RealmSessionPolicyTest`, `RealmUserProfileTest`, and both broker-login integration tests import the committed realms into a real 26.7 and exercise them.
- Back up Keycloak's database first.
  Its Liquibase migration is forward-only, so restoring that database is the only rollback.
- Verify against the running server, not the realm file: the Admin API's server info reports the version, the branded sign-in page still looks like itself, and a broker login still completes.
- Update the version the docs claim: ADR-0010's service table and the "verified live against 26.6" notes on the sessions and users adapters.

**Adoption, in order of worth.**

1. **Drop `manage-realm` from `axonia-svc`.**
   26.7 adds `manage-organizations`, `view-organizations`, and `query-organizations`, which cover creating organizations, their domains, their members, and linking identity providers to them, the exact set the backend performs.
   This is a realm change, so it needs both the realm JSONs and an idempotent Admin API script.
2. **Nothing else, deliberately.**
   Keycloak's SCIM server is realm-scoped and preview, while axonia's is per organization and live; organization group role mappings solve a problem [[docs/adr/0008-access-derives-solely-from-role-bindings.md]] already solves in axonia's own model; token exchange delegation competes with [[docs/adr/0015-impersonation-sessions-are-axonia-issued.md]]; brokering API v2 protects a call axonia never makes; multi-cluster, AuthZen, SSF, and verifiable credentials have no customer behind them.

Two 26.7 features are worth their own roadmap seeds later, not a rider on an upgrade: OAuth client metadata documents for MCP clients, which would let [[docs/roadmap/0024-bring-your-own-agent]] replace personal tokens with a PKCE sign-in from Claude Code, and the corrected WebAuthn discoverable-credential options, which make passkeys a credible second factor for the operators realm.

## What the open questions turned out to be

None of them was closed by argument.

- **Does `GET /admin/realms/{realm}/users/profile` still work once `manage-realm` is gone?**
  Yes, and it needs nothing narrower either.
  Measured against a running 26.7.3 with a service account holding exactly `query-groups`, `view-users`, `manage-users`, `manage-identity-providers`, `manage-organizations`, `view-organizations` and `query-organizations`: 200.
  `view-realm` is not required.
  Every other route the backend calls was measured in the same sitting, writes included, and all answered 2xx.
  The item assumed this needed a one-off live probe; it did not need to stay one.
  `axonia-dev-realm.json` is what Testcontainers imports and the integration suite drives the production adapters as that realm's `axonia-svc`, so the full gate now runs every one of those routes under the narrowed grant on every build.

- **Exact patch or minor tag?**
  Exact patch, `26.7.3`, and the answer came with machinery rather than a preference.
  `KeycloakVersionPinTest` holds the Dockerfile, `compose.yaml` and `SharedKeycloak` to one version and refuses a floating tag outright, and a `docker` ecosystem in `.github/dependabot.yml` now watches the Dockerfile so the next patch arrives as a PR instead of as silence.
  That PR arrives red, on purpose: dependabot edits the Dockerfile alone, so the pin test fails until a human syncs the other two.
  Until that sync the suite is still booting the old image, so the red PR is a proposal rather than a rehearsal; once the pins agree, CI boots the proposed image and drives real broker sign-ins against it.

## What was found along the way

- **26.7.3 still ships PatternFly v5.** This was the largest unknown in the whole item and the roadmap did not anticipate it.
  `themes/axonia/login` is CSS over `keycloak.v2` and names `pf-v5-c-` classes directly; a PatternFly major bump would have killed every one of those selectors silently, with the build green and the page half-reverted to stock.
  Checked by driving the real branded page at 1280px and at 390px: the parent still loads `vendor/patternfly-v5/patternfly.min.css`, the pink primary button, 16px card, Space Grotesk title, brand logo and styled social buttons all survive, and there is no horizontal overflow at phone width.
  26.7's horizontal action-button layout is present but the submit keeps `pf-m-block`, so the theme's full-width primary still wins.
  `login.css` needed no change, and now carries a dated note saying so.

- **Keycloak's built-in session idle default is unchanged at 1800 seconds on 26.7.3.**
  `bo-edge/wrangler.toml` pins the back office cookie to that number and justified it as a measurement taken on 26.6.
  It is now re-measured, and `OperatorsRealmTest` reads it back off the running server on every build rather than trusting the comment.

## Follow-on

Two 26.7 capabilities were deliberately left out of this item and are worth their own seeds.

- **OAuth client metadata documents for MCP clients**, which would let [[docs/roadmap/0024-bring-your-own-agent]] replace a member-minted personal token with a PKCE sign-in from the agent itself.
- **Corrected WebAuthn discoverable-credential options**, which make passkeys a credible second factor for the operators realm.
  That realm went away with the back office ([[docs/adr/0067-axonia-online-has-no-back-office]]), so only the first is still worth a seed.

## Success signal

The Admin API's server info reports 26.7.3, the full backend gate is green on the same image, a real broker sign-in completes on the branded pages, and `axonia-svc` no longer holds `manage-realm` in any realm.

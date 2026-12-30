# ADR-0036: The edge is the OAuth client, and the browser holds no lasting credential

- **Status:** Accepted (amended 2026-08-29 and 2026-09-06, see Amendments; its back office part no longer applies since ADR-0067)
- **Date:** 2026-08-29
- **Scope:** Repository-wide (`edge/`, `frontend/`, `backend/keycloak/`)
- **Roadmap:** [[docs/roadmap/0069-a-session-worth-sixty-days-of-trust.md]]
- **References:** [[docs/adr/0010-production-deployment-topology.md]], [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]], [[docs/adr/0025-every-response-carries-a-content-security-policy.md]]

## Decision

**The Cloudflare Worker at `axonia.dev` is the OAuth client.**
It performs the authorization-code exchange, holds the refresh token, and hands the browser a cookie it cannot open.

The refresh token travels inside that cookie, sealed with AES-GCM under `SESSION_COOKIE_KEY`, a Wrangler secret.
There is no session store: the cookie *is* the state, which is why this needs no Durable Object, no KV, and no paid Cloudflare plan.

Four routes are answered by the Worker and never proxied to the backend:

| Route | Does |
| --- | --- |
| `GET /auth/login` | Seals `state` and a PKCE verifier into a ten-minute `__Host-axonia-oauth` cookie, redirects to Keycloak |
| `GET /auth/callback` | Verifies `state` against that cookie, exchanges the code with the client secret, seals the session cookie |
| `POST /auth/refresh` | Spends the sealed refresh token, re-seals the rotated one, returns `{ accessToken, expiresIn, idToken }` |
| `POST /auth/logout` | Clears both cookies, ends the SSO session at Keycloak, returns the end-session URL |

**`axonia-frontend` becomes a confidential client.**
Its secret lives at the edge and never reaches a browser, so a refresh token obtained by any means is useless on its own: the token endpoint refuses it without client authentication.
Its redirect URI narrows from the whole origin to `/auth/callback`, and `webOrigins` empties, because the browser no longer calls Keycloak with XHR.

**Rotation is on:** `revokeRefreshToken: true` with `refreshTokenMaxReuse: 1`.

**The SPA keeps its access token in memory only.**
`react-oidc-context` and `oidc-client-ts` are removed from `frontend/`; `@/auth/session` exposes the same `useAuth()` contract, backed by the four routes above.

## Context

Roadmap 0069 opened on a finding: a sixty-day refresh token was sitting in `localStorage`, readable by anything achieving script execution on the origin, with the CSP of ADR-0025 the only thing in front of it.
It got there when a session lasted thirty minutes and was worth almost nothing, and the session-lifetime work of 2026-08-28 raised what it was worth without moving where it lived.

The roadmap framed the decision as whether a **custom Keycloak `Authenticator` SPI** was worth pinning the deployment to Keycloak internals.
That question existed only because the SPA was assumed to hold the token, which forces silent recovery to depend on Keycloak's own identity cookie, which is persistent only for a session flagged remember-me, which only `UsernamePasswordForm` can flag.
A member arriving through Google, GitHub or an employer's identity provider never passes through it - the same split that had already made the remember-me checkbox worthless.

Moving the client to the edge **dissolves that question rather than answering it**.
The persistent cookie becomes ours, so it covers every login route identically, with no compiled extension and nothing to re-validate on each Keycloak upgrade.

Three properties of the existing system made this cheap rather than sweeping, and all three were verified before the decision:

- **The edge already exists and is already mandatory.** ADR-0018 requires every request to arrive through a Worker, enforced by `EdgeGateFilter`. The Worker was a proxy with the token handling missing.
- **`login.axonia.dev` and `axonia.dev` are the same site.** Cookies between them are first-party, so no part of this depends on third-party cookie behaviour.
- **MCP and impersonation are separate credential paths already.** `PersonalTokenAuthenticationFilter` and the axonia-issued impersonation bearer of ADR-0015 do not ride the OIDC token, so neither was touched.

A BFF backed by a Durable Object was considered first and rejected as unnecessary once it was clear the cookie could carry the state.
Durable Objects *are* available on the Workers free plan (SQLite-backed, 100k requests/day), so this was not a constraint - it was simply more machinery than the problem needed. Workers KV was never viable: 1,000 writes a day, and eventually consistent, which rotation cannot tolerate.

## Consequences

| | Before | After |
| --- | --- | --- |
| Refresh token | `localStorage`, readable by any script | sealed in an `HttpOnly` cookie |
| Access token | `localStorage` | memory only, gone on tab close |
| What a successful XSS carries away | 60 days, usable offline | nothing durable |
| Token exchange | browser to Keycloak, public client | edge to Keycloak, with a client secret |
| A spent refresh token | still valid | rejected, and replay ends the session |
| Redirect URI | `https://axonia.dev/*` | `https://axonia.dev/auth/callback` |

- **The organization scope moved into the cookie.** A refresh grant can only narrow scope, so an `organization:<alias>` scope must ride the authorize request and be re-requested on every renewal. It was persisted in `localStorage` and folded into the bootstrap scope; the authoritative copy is now server-side, where no script can lose or edit it.
- **`invalid_scope` recovery moved to the Worker.** When Keycloak refuses a dead organization scope, the callback drops the organization and restarts the login once, under its own one-shot guard. `isInvalidOrganizationScopeError` and the session-storage loop guard are deleted; `AuthScopeRecovery` now only reconciles the remembered organization with what the returned token actually holds.
- **Local development runs the same module.** `frontend/dev-auth.ts` is a Vite plugin that serves `/auth/*` by calling `handleAuth` from `edge/src/auth.ts` directly. `edge/src/auth.ts` is therefore compiled twice, by workerd and by Node, which is why its buffer types are spelled `Uint8Array<ArrayBuffer>` rather than left bare.
- **Two new secrets, and losing either breaks sign-in loudly.** `OIDC_CLIENT_SECRET` must equal the realm's client secret; `SESSION_COOKIE_KEY` seals the cookie. Rotating the sealing key signs everybody out, which is blunt but is a genuine "end every session everywhere" lever.
- **The realm import cannot deliver any of this to production.** It is skip-if-exists, so `backend/keycloak/configure-web-client.sh` ships alongside, in the same shape as `configure-sessions.sh`, and the deployment is not done until it has been run.

## Trade-offs

- **XSS is mitigated, not solved.** A script running on the origin can still call `/auth/refresh` and obtain an access token for as long as the page is open. That is true of every BFF and is not claimed to be fixed. What changes is that nothing durable can be exfiltrated, which is the difference between a compromised page-load and a compromised account.
- **`refreshTokenMaxReuse: 1` weakens reuse detection by exactly one replay.** Zero is the stricter setting and was rejected because two tabs renewing in the same instant would end the session for both. The browser elects a single renewer with the Web Locks API and the shared cookie converges the loser onto the rotated token, so a genuine race is already rare; one reuse is the margin for what those do not cover.
- **Sign-in now depends on the Worker.** Previously the browser could reach Keycloak on its own. If the Worker is down nobody can sign in - though under ADR-0018 nobody could use the product either, so this concentrates an existing dependency rather than adding one.
- **The `__Host-` prefix requires `Secure`, which Safari does not grant `http://localhost`.** Local development in Safari therefore needs the `dev-local.axonia.dev` tunnel, which already exists for the payment form. Chrome and Firefox treat localhost as a secure context and work as-is.
- **`edge/src/auth.ts` is now shared source between two packages.** That is deliberate - one implementation cannot drift from itself - but it means an edit made for workerd must still typecheck under Node, and the frontend gate is what catches it.

## Amendments

- **Amended 2026-08-29.**
  This ADR was written about one Worker and one realm, and its Scope line still reads `edge/`, `frontend/`, `backend/keycloak/`.
  It now governs two Workers.
  `axonia-bo-edge` at `bo.axonia.dev` is the OAuth client for the `operators` realm and the `axonia-backoffice` client, exactly as `axonia-edge` is for `axonia` and `axonia-frontend`, and the operator access runbook and the back office's product page both cite this ADR as the decision behind operator sign-in.

  The decision recorded above is unchanged, and so is every property it claims.
  What is added is that the operator surface is held to it too, and that "the edge is the OAuth client" is now a rule about a class of Workers rather than about one of them.

  **One implementation, two configurations.**
  `bo-edge/src/auth-routes.ts` re-exports `edge/src/auth.ts` rather than copying it, so both hosts run the same four routes, the same sealing and the same state check.
  Everything that genuinely differs between them is `[vars]`: the issuer, the client id, `SESSION_MAX_AGE_SECONDS` and `COOKIE_NAME_PREFIX`.
  The session lifetime moved out of a code constant for this reason - sixty days is the customer realm's idle timeout and thirty minutes is the operators realm's, and a shared constant would have handed one of them the other's.
  The cookie prefix differs because a cookie is scoped by hostname and not by port, so on a developer's machine two dev servers on different ports share one cookie jar, and a single name would have signing into the back office clobber the customer session open in the next tab.

  **The operators realm keeps Keycloak's built-in thirty-minute idle timeout, deliberately.**
  The customer realm raised it to sixty days because staying signed in is a product promise; nothing promises that to a surface that can read every tenant's data.
  Neither operators realm file declares any `ssoSession*` field, and `OperatorsRealmTest` fails if one appears, because the Worker's cookie lifetime is pinned to that default from the other side.

  **`axonia-backoffice` is confidential in both operators realms**, its redirect URIs narrow to exactly `<origin>/auth/callback`, and its `webOrigins` empties, for the reasons the Decision gives for `axonia-frontend`.
  `backend/keycloak/configure-web-client.sh` delivers this to a realm that already exists, and is shared between the two realms rather than duplicated.

  **A shared module is a shared blast radius**, and that is the cost of this extension.
  A change under `edge/src/` now reaches four gates and two deployments, so `.github/workflows/ci.yml`, `.githooks/pre-push` and `.github/workflows/deploy.yml` all name it beyond the `edge` app itself.
  The deploy filter is the one that matters most: it decides what is running in production, and a fix to the shared auth module that redeployed only `axonia.dev` would leave `bo.axonia.dev` serving the unpatched copy indefinitely, and green.

- **Amended 2026-09-06.**
  This ADR was written about one OAuth flow at the edge, the one that signs somebody in.
  It now governs a second, which deliberately establishes no session.

  An administrator configuring a customer's identity provider needs to know whether it actually works, and the only honest answer is a real brokered sign-in through that provider.
  The stance recorded above is what makes that answer possible without handing a browser a credential: the edge is the OAuth client, so it can walk a login and throw the result away.
  It is recorded here rather than as an ADR of its own because it is a second flow of one decision, not a second decision.

  **Two more routes, and neither sets the session cookie.**

  | Route | Does |
  | --- | --- |
  | `GET /auth/sso-test?alias=&ticket=&connectionId=&returnTo=` | `login()`'s machinery with `kc_idp_hint={alias}` and `prompt=login` on the authorize URL, a `redirect_uri` of `/auth/sso-test/callback`, and its handoff sealed into a cookie of its own |
  | `GET /auth/sso-test/callback` | Exchanges the code, posts the token and the ticket to the backend, ends the test session by RP-initiated logout with `id_token_hint`, and returns to the wizard |

  The handoff rides a cookie of its own rather than `__Host-axonia-oauth`, so a real login running concurrently in the same browser is never clobbered.
  The scope is fixed at `openid profile email` rather than read off the URL, unlike `login()`: this link is copyable and is meant to be opened in a browser nobody here controls.
  A code exchange that fails is recorded as a failed test rather than raised as a broken page, because the person running it needs an answer about the connection.

  **`/auth/sso-test/callback` is a registered redirect URI on `axonia-frontend`**, under the same rule that keeps `/discover` registered, and delivered by `backend/keycloak/configure-web-client.sh` because `--import-realm` is skip-if-exists.
  That script's `SSO_TEST_PATH` guard refuses to register the path on any client other than `axonia-frontend` unless it is named explicitly.
  The reason is in its comments and is worth restating: `edge/src/auth.ts` is shared source, so every Worker running `handleAuth` already answers that route, and Keycloak refusing the callback is the only thing standing between the operator host and a live, fully functional brokered-sign-in surface nobody asked for.
  A forgotten `SSO_TEST_PATH` would fail by working, with the script's own read-back agreeing with its own computed value and printing "Done."

  **Authorization is captured before the walk rather than at the callback, and the original reason for that was wrong.**
  The obvious design has the callback write the verdict as the administrator, gated by `sso:write`.
  The argument first written down against it was that the test would replace the administrator's Keycloak session and kill the refresh token sealed in their cookie before the callback could use it.
  Measured on 2026-09-05 against Keycloak 26.7.3, realm `axonia-dev`, broker `customer-acme`, that is not what happens.
  Keycloak **refuses the second sign-in** instead, answering `HTTP 400` with "You are already authenticated as different user ... Please sign out first." and the event `error="different_user_authenticated"`.
  The `KEYCLOAK_IDENTITY` cookie is left byte-identical, the server-side session survives, and the administrator's refresh token still answers `200`.

  The conclusion survives the correction, for a different reason than the one drafted.
  A test that cannot run where the administrator is signed in must run somewhere they are not: a private window, or a colleague's browser in the customer's directory.
  There is no axonia session in that browser at all, so there is no `sso:write` to gate the write with, and there never was going to be.

  **So `POST /sso/connections/{id}/test-ticket` is gated by `sso:write` and minted while the administrator is still authenticated.**
  The ticket is short-lived, single-use, bound to one connection, opaque, stored hashed and redeemable once.
  What it is not is a session: it authorises exactly one write about exactly one connection and carries no identity.
  The edge seals it into the test cookie and presents it at the callback, and `POST /sso/connections/{id}/test-result` is gated by the ticket rather than by a caller's permission.
  It is load-bearing twice, because it is also what makes the copyable test link work: anybody in the customer's directory can run the test holding no axonia standing at all.

  **`prompt=login` is load-bearing and must not be dropped.**
  Without it the `Cookie` authenticator answers before `Identity Provider Redirector` ever runs, the `kc_idp_hint` is ignored entirely, and the browser is handed a validly signed realm token for whoever is already signed in, in one hop, having never contacted the customer's provider.
  That verifies against the JWKS perfectly and looks exactly like a pass while proving nothing.
  `ConnectionTestVerdict` therefore also refuses to record `PASSED` for a token whose `identity_provider` claim does not name the connection under test.

  **The backend verifies the posted token against the realm's JWKS rather than trusting claims parsed at the edge.**
  `tenantProvedAt` decides Microsoft Graph access and, under [[docs/adr/0039-a-microsoft-issued-domain-is-proved-by-the-directory-that-issued-it.md]], email-domain ownership.
  A fact that heavy has to rest on a signature rather than on an assertion made by another of our own components.

  **One real side effect belongs in the record.**
  A refused attempt still runs `Create User If Unique` before it refuses, so it leaves a user in the realm with no federated identity, who will meet the account-linking screen on their next genuine sign-in.
  That is stated in the wizard's copy rather than left to a support ticket.

  **`test-ticket` is refused under impersonation**, and named as such in `ImpersonationWriteGuardTest`.
  A ticket outlives the session that minted it and is redeemable by anybody holding the link, which is exactly the kind of credential an impersonation session is bounded against leaving behind.
  `test-result` falls under the same blanket `/axonia/sso/**` refusal, and is reached anonymously: a caller with no security context is not an impersonated operator, so it passes the guard rather than being refused by it or raising on a claim that is not there.

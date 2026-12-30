# Roadmap: A session worth sixty days of trust

- **Status:** Shipped
- **Stakeholders:** Member (primary) · Leadership (secondary, the ones asked to sign the security review)
- **Theme:** Identity & access
- **Date:** 2026-08-29
- **Decision:** [[docs/adr/0036-the-edge-is-the-oauth-client.md]]

## Problem / Opportunity

Members now stay signed in for a sliding sixty days, and that promise rested on one thing: a refresh token sitting in `localStorage`.
It got there when a session lasted thirty minutes and was worth almost nothing.
It became a sixty-day credential for the member's whole account, kept where any script running on the origin could read it, and three separate weaknesses met on it: it was readable, it was not rotated, and it could not be taken back.

## Why it matters

The exposure scales with the promise.
Sixty days of staying signed in is worth having, and it is exactly what makes the stored credential worth stealing, so the two have to be designed together rather than one shipped ahead of the other.

There is also a question from outside.
Companies arriving through their own identity provider will ask how sessions are held and revoked, and "a long-lived token in browser storage, never rotated, revocable only by an administrator in Keycloak" is a poor answer to give a security reviewer.

## The decision this turned on, and how it dissolved

This item was written expecting to turn on one question: whether a custom Keycloak `Authenticator` SPI was worth pinning the deployment to Keycloak internals.
That question only existed because the SPA was assumed to hold the token, which makes silent recovery depend on Keycloak's identity cookie being persistent, which only a password login can arrange.

Moving the OAuth client to the edge Worker removes the question rather than answering it.
The persistent cookie becomes ours, so it covers a Google, GitHub or enterprise login exactly as it covers a password one, with no compiled extension and nothing to re-validate on each Keycloak upgrade.
The full reasoning, the rejected alternatives, and the trade-offs that remain are in ADR-0036.

## Shipped

- **The edge is the OAuth client.** `/auth/login`, `/auth/callback`, `/auth/refresh` and `/auth/logout` are answered by the Worker. The refresh token is sealed with AES-GCM into `__Host-axonia-session`, and the browser holds a short-lived access token in memory and nothing else.
- **The web client is confidential**, with `/auth/callback` as its only redirect URI and no web origins, so a refresh token obtained by any means is useless without the client secret.
- **Rotation with reuse detection**, at `refreshTokenMaxReuse: 1` - the margin for two tabs renewing at once, which the browser also guards with a cross-tab lock.
- **`oidc-client-ts` and `react-oidc-context` are gone from the frontend.** `@/auth/session` keeps the same `useAuth()` contract.
- **Local development runs the same module the edge runs**, through a Vite plugin, rather than a second implementation that would drift.
- **`configure-web-client.sh`**, because the realm import is skip-if-exists and would otherwise leave production on the old public client with a green build.

Verified end to end against the real local Keycloak, not only in unit tests: a real identity-first sign-in leaves nothing in `localStorage` or `sessionStorage`, the session cookie is `HttpOnly` and invisible to `document.cookie`, a reload renews silently without visiting the login form, and the cookie comes back re-sealed, which is rotation actually happening.

Then the two halves that were still owed:

- **Signed-in sessions.** Account settings now list every session Keycloak holds for the member, most recently seen first, each one individually revocable, with a single action that ends all of them.
  The session in use is marked from the token's `sid` claim, which is present and identical across renewal - measured on the refresh grant `/auth/refresh` itself uses, not only on a password grant.
  Nothing is stored in axonia's database: an outbound port reads and revokes at Keycloak, and every route is scoped by the caller's own subject with no parameter anywhere that names a person.
- **Sessions, not devices**, exactly as the narrowing above said it would have to be.
  Keycloak records an address and two timestamps; no row claims a browser, a platform or a place, and no copy promises one.
- **"Sign out everywhere" ends the current session too**, and signs the asking browser out with it.
  Keycloak's call cannot exclude the caller, and a member reaching for this after losing a laptop is asking for nothing to survive it.
- **Revocation is not instant, and the product does not pretend otherwise.** Ending a session kills it at Keycloak; a page left open elsewhere keeps working until its next silent renewal is refused.
  Only the browser doing the asking is described as signed out now, because only it also has its sealed cookie cleared.
- **The whole surface is refused to an impersonated session**, at the backend rather than only in the settings rail.
  An impersonation bearer carries the target member's subject, so the read would hand an operator a real member's real sessions and the revoke would sign them out of every device they own.
- **The back office**, in the same shape as the customer side rather than a second implementation of it.
  `bo-edge` is the OAuth client for the operators realm, `axonia-backoffice` is confidential, and the SPA holds a short-lived access token in memory.
  The Worker's session lifetime and cookie names became configuration before any of it, so the operators realm keeps its own thirty-minute idle instead of inheriting sixty days, and the two apps no longer share a cookie on `localhost`.
  `edge/src/` is now a library both Workers import, which is what keeps the one implementation from drifting from itself.

Verified in real browsers as well: two Chromium contexts signed in as the same member through the real login form, one presses "Sign out everywhere" and lands on the signed-out page immediately, and the other, which touched nothing, meets the sign-in form at its next renewal.
That is exactly what the page's copy promises and no more, measured rather than assumed.
The address a row shows was proven to be the member's own rather than the proxy's against a Keycloak carrying the production image's `KC_PROXY_HEADERS`.

## Open questions

- **Answered: should "sign out everywhere" also end the session the member is using at the time?** It does.
  Keycloak offers no way to end every session but the caller's, and the member reaching for this has usually just lost a device, so the honest reading of the act is that nothing survives it - the asking browser included, which is returned to the sign-in page on the spot.
- Does the in-memory access token survive the impersonation flow cleanly? Signed-in sessions did not settle this: that surface is refused to an impersonated session outright rather than made to work inside one.

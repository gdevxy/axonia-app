---
name: verify
description: Drive the real axonia app in Playwright to verify a frontend change end to end - stack check, driving the real Keycloak login form, and the traps that produce blank pages or false failures
---

# Verifying a frontend change against the real stack

## Stack check (usually already running)

```bash
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
docker ps --format '{{.Names}} {{.Status}}'          # axonia-postgres, axonia-keycloak (8081), axonia-mailpit
curl -s localhost:8080/actuator/health                # {"status":"UP"} = backend is up (edge gate exempts this path)
curl -s -o /dev/null -w '%{http_code}' localhost:3000 # 200 = vite dev server up
```

Boot order if missing: compose file `backend/compose.yaml`, then backend `JAVA_HOME=/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home ./mvnw -pl cloud -am -DskipTests spring-boot:run -Dspring-boot.run.profiles=DEV`, then `pnpm dev` (MUST get port 3000; Keycloak only whitelists that redirect_uri).

## Auth: drive the real login form

**There is no token to seed.** ADR-0036 moved the session out of the browser: the refresh token lives in a sealed `HttpOnly` cookie the Worker (locally, the Vite plugin `frontend/dev-auth.ts`) owns, the access token lives in React state, and `oidc-client-ts` is gone. Nothing written into `localStorage` authenticates anything any more.

Sign in by driving Keycloak's form. `page.goto("http://localhost:3000/auth/login?returnTo=/<route>&scope=openid+profile+email+organization%3Adefault")` redirects out to `http://localhost:8081/realms/axonia-dev/...`; the callback seals the cookie and lands on `returnTo`.

- The `organization:` scope must ride **this** URL. `/auth/login` reads it off the query string and defaults to `openid profile email`; a refresh grant can only narrow scope, so a session started without it never gets the `org` claim and every `/admin/*` route renders blank forever.
- The realm has `organizationsEnabled`, so the login is **identity-first: two pages, not one.** Fill `#username`, submit, wait for navigation, then fill `#password` and submit. A script that fills both on the first page fills nothing and times out on a selector that is not there yet. Keycloak's login is plain server-rendered HTML - no JS to wait for.
- `alice` / `password` on `axonia-dev`.
- Chromium is fine on `http://localhost:3000`: the cookie is `__Host-` prefixed and therefore `Secure`, and Chrome treats localhost as a secure context. Safari does not, and needs the `dev-local.axonia.dev` tunnel.

For direct API calls, take the access token from the app rather than minting one: `POST /auth/refresh` on the origin returns `{accessToken, expiresIn, idToken}` for the cookie the browser already holds. Use it as a Bearer through the dev proxy at `http://localhost:3000/axonia/...` (create throwaway fixtures, assert persistence, clean up with DELETE afterwards - never mutate real records like live SSO connections). The proxy stamps the edge gate's `X-Axonia-Edge-Auth` header for you. The gate is off in DEV, so a call straight at `localhost:8080/axonia/...` reaches the app and gets a `401` without a valid Bearer, never the gate's `403`.

## Script mechanics

- Script lives under `frontend/` (resolves `@playwright/test`; import `{ chromium }` from it) and is a plain `.mjs` run with `node`. Delete it afterwards - stray `.mjs` files fail the frontend gate's eslint.
- Never route/stub on `**/axonia/**` globs: the repo directory is named axonia, so that glob catches Vite's own module URLs and React never mounts (blank page, no console error).

## Assertion traps (cost real debugging time)

- Playwright `getByText` and `getByRole({name})` match case-insensitively by default; pass `exact: true` when the case IS the assertion (e.g. lowercasing behavior).
- `locator.press()` focuses programmatically, which puts the caret at position 0 - Backspace then deletes nothing and the value silently stays. Clear inputs with `ControlOrMeta+A` then `Backspace`.
- `page.keyboard.insertText(...)` is the reliable way to "paste" multi-character text (fires the input event, no clipboard permissions needed).
- Measure geometry in-page (`el.scrollWidth - el.clientWidth`) instead of eyeballing PNGs; screenshots catch animations mid-flight.
- `locator.hover()` teleports the pointer, and react-aria's `useHover` ignores a `pointerenter` with no preceding pointer movement (it reads as the page loading under a stationary cursor). A hover tooltip then never opens and looks broken. Move the mouse along a path instead: `page.mouse.move(x0, y0)`, then `page.mouse.move(cx, cy, { steps: 25 })`. Focus (`locator.focus()`) opens the same tooltip and is the quicker check that the wiring exists at all.
- The shell behind an open modal is backdrop-blurred in screenshots - that is the overlay design, not a rendering bug.
- One `ERR_NAME_NOT_RESOLVED` console error on load comes from an external resource fetch blocked by the sandboxed network; ignore it unless it names a localhost URL.

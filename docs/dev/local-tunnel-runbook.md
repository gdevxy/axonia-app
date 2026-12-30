# Local tunnel runbook

- **Scope:** Repository-wide.
  Touches `backend/`, `frontend/`, the local Keycloak realm, and a Cloudflare tunnel on the developer's machine.
- **Decision:** [[docs/adr/0036-the-edge-is-the-oauth-client]]
- **Updated:** 2026-12-29

## When it is needed

Most local work needs no tunnel: `http://localhost:3000` is enough in Chrome and Firefox.
The named tunnel serves the local app at `https://dev-local.axonia.dev`, which is needed for two things.

- **Signing in with Safari.**
  The session cookie is `Secure`, and Safari does not grant that to `http://localhost`.
- **Following a link or loading an image from a locally sent mail.**
  The DEV profile sets `axonia.public-base-url` to `https://dev-local.axonia.dev`, so those addresses answer only while the tunnel is connected.

## Start it

```sh
# 1. the stack
cd backend && docker compose up -d

# 2. the backend
./mvnw -pl cloud -am -DskipTests spring-boot:run -Dspring-boot.run.profiles=DEV

# 3. the dev server
cd frontend && pnpm dev

# 4. the tunnel
cloudflared tunnel run axonia-local
```

Then browse `https://dev-local.axonia.dev`.
The page calls the API on its own origin, and the dev server passes those calls on to the backend, so nothing else needs a setting.

## One-time setup

```sh
cloudflared tunnel login
cloudflared tunnel create axonia-local
cloudflared tunnel route dns axonia-local dev-local.axonia.dev
```

`~/.cloudflared/config.yml`:

```yaml
tunnel: axonia-local
credentials-file: /Users/<you>/.cloudflared/<tunnel-uuid>.json

ingress:
  - hostname: dev-local.axonia.dev
    service: http://localhost:3000
  - service: http_status:404
```

No certificate is needed: Cloudflare terminates TLS and `cloudflared` forwards plain HTTP to the dev server.

The repository already admits the host.
`frontend/.env.development` names it in `DEV_ALLOWED_HOSTS`, which `frontend/vite.shared.ts` reads into the dev server's `allowedHosts`, and `backend/keycloak/axonia-dev-realm.json` carries its redirect URIs.

## Failure modes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `530`, body says `error code: 1033` | The hostname's DNS route exists but no tunnel is connected | `cloudflared tunnel run axonia-local`. **Not** `cloudflared tunnel --url ...`, which starts a throwaway tunnel on a random name and ignores `config.yml` |
| A changed `config.yml` has no effect | `cloudflared` reads its config once at startup | Restart it |
| Keycloak: `Invalid parameter: redirect_uri` | The running realm admits `localhost` only, and the redirect URI is an exact path | Re-run `backend/keycloak/configure-web-client.sh axonia-dev` with `APP_ORIGIN="http://localhost:3000 https://dev-local.axonia.dev"` |

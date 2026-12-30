# Local SSO Verification: Two-Realm Brokering

> Part of [[backend]]  
> See also: [[local_idp]] for the axonia-dev realm and seeded users.

This guide walks through verifying the end-to-end SSO flow locally: a customer IdP
(`customer-acme`) is federated into the `axonia-dev` realm via OIDC brokering.
`erin@acme.example` authenticates on the customer IdP and lands in tenant `acme` in
axonia — without a local password in `axonia-dev`.

---

## Prerequisites

- Docker (or Docker Desktop / Podman) running
- `backend/compose.yaml` starts a single Keycloak 26.x instance that imports **both**
  realm files:
  - `keycloak/axonia-dev-realm.json` — the axonia platform realm
  - `keycloak/customer-acme-realm.json` — the simulated customer IdP realm

---

## Step 1 — Start Keycloak

```bash
# from the backend/ directory
docker compose up keycloak -d
```

Wait until the health endpoint is reachable (typically 20–30 s):

```bash
curl -s http://localhost:8081/realms/axonia-dev/.well-known/openid-configuration | python3 -m json.tool | head -5
curl -s http://localhost:8081/realms/customer-acme/.well-known/openid-configuration | python3 -m json.tool | head -5
```

Both should return JSON. Keycloak imports a realm only when it does not already exist —
if the container was previously started, stop it and remove the container:

```bash
docker rm -f axonia-keycloak && docker compose up keycloak -d
```

---

## Step 2 — Add an OIDC IdP in the axonia-dev realm (simulate the Login-methods screen)

The axonia "Login methods" admin screen will drive these steps via the backend
API. Until then, configure them manually in the Keycloak admin console.

1. Open **http://localhost:8081** and log in as `admin` / `admin`.
2. Switch to realm **axonia-dev** (top-left drop-down).
3. In the left nav go to **Identity Providers → Add provider → OpenID Connect v1.0**.
4. Fill in the form:

| Field | Value |
|---|---|
| Alias | `customer-acme` |
| Display name | `Acme Corp (OIDC)` |
| Discovery endpoint | `http://localhost:8081/realms/customer-acme/.well-known/openid-configuration` |
| Client ID | `axonia-broker` |
| Client secret | `broker-secret` |

   Click **Add** (Keycloak auto-fills the OIDC endpoints from the discovery URL).

5. **Attribute mapper — bind the brokered login to tenant `acme`:**
   After saving the IdP, open it again → **Mappers** tab → **Add mapper**:

| Field | Value |
|---|---|
| Name | `tenant-claim` |
| Mapper type | `Hardcoded Attribute` |
| User Attribute | `tenant` |
| Attribute Value | `acme` |

   This stamps every user brokered from `customer-acme` with `tenant=acme`, which the
   `axonia-frontend` client's `oidc-usermodel-attribute-mapper` then includes in the JWT.

6. *(Optional)* To require all `acme` tenant logins to go through the IdP (no local
   password fallback), add an **Authentication flow** binding or an identity-first login
   policy — out of scope for this smoke test.

---

## Step 3 — Authenticate as Erin

### Via the Keycloak login page (browser)

1. Start the backend and frontend: `./mvnw -pl cloud -am spring-boot:run -Dspring-boot.run.profiles=DEV`
   in `backend/` and `pnpm dev` in `frontend/`.
2. Open **http://localhost:3000** and click **Login**.
3. On the Keycloak login page you should see a **Acme Corp (OIDC)** button (or similar IdP
   link). Click it.
4. You are redirected to the `customer-acme` login page. Log in as:
   - Username: `erin@acme.example`
   - Password: `password`
5. After the first-broker-login profile review (first time only), you land back in the axonia frontend.

### Verify the tenant claim

```bash
# 1. Get a token via direct grant on the OIDC broker flow is not possible — use the
#    token from the browser session's local-storage (DevTools → Application → Local Storage)
#    and inspect it at https://jwt.io, or POST to the token introspection endpoint.

# 2. Call /axonia/me with the browser session's Bearer token (copy from DevTools).
#    X-Axonia-Edge-Auth is what the vite dev proxy stamps for the browser; a DEV backend
#    enforces the edge gate, so a direct curl has to send it or it gets a bare 403.
curl -s -H "Authorization: Bearer <token>" \
  -H 'X-Axonia-Edge-Auth: local-dev-edge-secret' \
  http://localhost:8080/axonia/me | python3 -m json.tool
```

The response should show Erin's user record with `"tenant": "acme"`.

---

## Production model: Keycloak Organizations

The dev realm uses a `tenant` **user attribute** mapper as a stand-in for the production
model. In production, Keycloak Organizations (available since Keycloak 25) should be used
instead:

- **One Organization per tenant** (e.g. org `acme` for tenant `acme`).
- The organization identity provider maps `customer-acme` (or the real enterprise SAML/OIDC
  IdP) to the `acme` org; org membership drives the `tenant` claim via an
  `oidc-organization-membership-mapper` (or a script mapper reading `kc_org.name`).
- Local password users (alice/bob/carol/dave) become org-member records in the `default`
  and `acme` orgs respectively.

The Organizations JSON export format is complex and changes between minor Keycloak releases.
For the dev realm it is simpler to keep the attribute mapper and configure Organizations
via the admin console on any environment that needs it.

**Service-account grants needed for org management:**

The `axonia-svc` service account must hold the following `realm-management` client roles
before the backend can create/update identity providers and org memberships programmatically:

| Role | Purpose |
|---|---|
| `query-groups` | List realm groups (already granted) |
| `view-users` | Read user profiles (already granted) |
| `manage-identity-providers` | Create/update/delete IdP connections |
| `manage-users` | Provision brokered users and set `tenant` attribute |

Grant via Keycloak admin console (Keycloak 26): **Clients → `axonia-svc` → "Service Account Roles" tab → Assign role → filter by client `realm-management` → assign `manage-identity-providers`** (and `manage-users` for user provisioning).

---

## SAML variant

If the customer IdP uses SAML 2.0 instead of OIDC, the flow is identical at a conceptual
level; only the IdP type changes:

1. In **Identity Providers**, choose **SAML v2.0** instead of OpenID Connect.
2. Provide the customer IdP's **metadata URL** or paste the XML metadata.
3. Download axonia's **SP metadata** from the generated endpoint and register it in the
   customer IdP (replaces the `axonia-broker` OIDC client registration).
4. The `tenant-claim` hardcoded attribute mapper works the same way.

For the local dev simulation, OIDC is simpler (Keycloak can act as both IdP and SP without
certificate handling for local-only traffic).

---

## Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `customer-acme` IdP button missing | IdP not yet configured or wrong realm | Check step 2 |
| Login loops back to axonia-dev | `redirectUris` mismatch in `axonia-broker` client | Ensure `http://localhost:8081/realms/axonia-dev/broker/customer-acme/endpoint` is in the `axonia-broker` client's allowed redirect URIs |
| `tenant` claim absent | Attribute mapper not set | Add the `Hardcoded Attribute` mapper on the IdP (step 2.5) |
| `401 invalid_client` on group discovery | Service account misconfigured | Export `AXONIA_IDP_KEYCLOAK_CLIENT_ID=axonia-svc` and `AXONIA_IDP_KEYCLOAK_CLIENT_SECRET=s3cr3t` before starting the backend |
| Realm not re-imported | Container reused from before | `docker rm -f axonia-keycloak` then restart |

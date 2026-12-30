#!/usr/bin/env bash
#
# Provision bob and carol over the REAL SCIM 2.0 endpoint with org-unit labels, so the
# community-health "cross-team reach" dial has data to show locally.
#
# It exercises the genuine path end to end - no DB poking:
#   1. password-grant alice (Tenant Owner) against the axonia-dev Keycloak realm
#   2. mint a SCIM bearer token via POST /axonia/scim-tokens. The token is minted for the
#      caller's OWN Organization (derived from alice's token - 'default' in DEV); there is
#      no organization id to pass. Tokens are additive since the single-Organization
#      collapse, so each run mints a fresh one (harmless in dev).
#   3. POST (or PATCH, on re-run) /scim/v2/Users for bob and carol with the SCIM
#      enterprise extension. The mapping is organization -> business_unit,
#      division -> department, department -> team (see ScimUserMapper).
#
# bob and carol get DISTINCT teams in the same business unit, so platform-guild reports
# 1 business unit, 2 departments, 2 teams. dave (tenant acme) is left untouched, so any
# acme view keeps reading "unavailable" - the side-by-side contrast.
#
# AFTER running this: log in once as bob and carol (password `password`) AND enter an
# Organization from the lobby, so their Keycloak sub attaches to the SCIM-provisioned rows
# (findActiveSublessByEmail + attachSub). Entering is not optional: attachSub runs off the
# `org` claim, and a token only carries one once the login asked for `organization:<alias>`.
# A session left sitting in the lobby attaches nothing. Until the sub attaches, reach - which
# keys contributors by sub - does not count them, and the Platform Guild roster renders both
# of them as "Deleted member".
#
# Requirements: the app running with the DEV profile (port 8080) and Keycloak up
# (compose.yaml, port 8081). curl and python3 on PATH. Safe to re-run.
# A DEV backend enforces the edge gate, so every call below carries X-Axonia-Edge-Auth.
set -euo pipefail

KC_BASE_URL="${KC_BASE_URL:-http://localhost:8081}"
KC_REALM="${KC_REALM:-axonia-dev}"
KC_CLIENT="${KC_CLIENT:-axonia-frontend}"
# axonia-frontend is a CONFIDENTIAL client since ADR-0036 moved the OAuth code exchange onto the
# edge, so a password grant naming it is refused 401 unless it authenticates the client too. This is
# the checked-in dev-realm secret from axonia-dev-realm.json - local only, and the same constant
# frontend/dev-auth.ts and SharedKeycloak hand to Keycloak.
KC_CLIENT_SECRET="${KC_CLIENT_SECRET:-local-dev-client-secret}"
APP_BASE_URL="${APP_BASE_URL:-http://localhost:8080}"
ADMIN_USER="${ADMIN_USER:-alice}"
ADMIN_PASS="${ADMIN_PASS:-password}"

# A DEV backend enforces the edge gate, so every call to APP_BASE_URL has to prove it came
# through our edge. Locally the two vite proxies do that for the browser; a script has to do it
# itself. The value is the checked-in local constant from
# backend/core/src/main/resources/axonia-core.properties - it protects nothing, it only makes
# the local request path identical in shape to production.
EDGE_SECRET="${EDGE_SECRET:-local-dev-edge-secret}"
EDGE=(-H "X-Axonia-Edge-Auth: ${EDGE_SECRET}")

ENT="urn:ietf:params:scim:schemas:extension:enterprise:2.0:User"

note() { printf '\033[36m▶ %s\033[0m\n' "$*"; }
ok()   { printf '\033[32m✓ %s\033[0m\n' "$*"; }
die()  { printf '\033[31m✗ %s\033[0m\n' "$*" >&2; exit 1; }

# Fail fast with a clear message if a dependency is down, instead of letting curl return
# nothing and python choke on an empty body further in. "Listening" means ANY HTTP response
# at all - a protected endpoint answering 401 still proves the server is up - so probe the
# status code and treat only 000 (no connection) as down.
# On a refused connection curl exits non-zero but STILL writes '000' through -w, so a trailing
# `|| echo 000` appended a second one and every caller was comparing against '000000': the preflight
# passed with nothing listening at all, and the script died on an empty body several curls later.
status_of() { local code; code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 3 "$@" 2>/dev/null)" || true; echo "${code:-000}"; }
listening() { [ "$(status_of "$1")" != "000" ]; }
listening "${KC_BASE_URL}/realms/${KC_REALM}/.well-known/openid-configuration" \
  || die "Keycloak not reachable at ${KC_BASE_URL} (realm ${KC_REALM}). Start it: compose.yaml brings it up on 8081."

# The backend probe cannot use listening(): with the edge gate on, a refusal is a perfectly
# healthy 403, so "any response at all" would pass the preflight and the script would die
# several curls later on an opaque empty body. Send the stamp and tell the two apart.
APP_STATUS="$(status_of "${EDGE[@]}" "${APP_BASE_URL}/axonia/organizations/current")"
case "${APP_STATUS}" in
  000) die "Backend app not reachable at ${APP_BASE_URL}. Start it first: cd backend && ./mvnw -pl cloud -am -DskipTests spring-boot:run -Dspring-boot.run.profiles=DEV" ;;
  403) die "Backend at ${APP_BASE_URL} refused the edge stamp (403). EDGE_SECRET '${EDGE_SECRET}' is not in axonia.edge.shared-secrets; check backend/core/src/main/resources/axonia-core.properties." ;;
esac

note "Authenticating ${ADMIN_USER} against ${KC_REALM} (password grant, ${KC_CLIENT})"
TOKEN_RESPONSE="$(curl -sS -X POST \
  "${KC_BASE_URL}/realms/${KC_REALM}/protocol/openid-connect/token" \
  -d grant_type=password -d "client_id=${KC_CLIENT}" -d "client_secret=${KC_CLIENT_SECRET}" \
  -d "username=${ADMIN_USER}" -d "password=${ADMIN_PASS}")"
# Read the body rather than letting -f swallow it: Keycloak names the reason in there, while the
# bare `curl -f | python3` this replaces surfaced a JSONDecodeError on empty stdin instead.
ADMIN_TOKEN="$(printf '%s' "${TOKEN_RESPONSE}" \
  | python3 -c 'import sys,json; print(json.load(sys.stdin).get("access_token",""))' 2>/dev/null || true)"
[ -n "${ADMIN_TOKEN}" ] || die "Password grant for ${ADMIN_USER} on ${KC_REALM} failed: ${TOKEN_RESPONSE}"
ok "Got admin token"

# POST /axonia/scim-tokens mints a token for the CALLER'S OWN Organization (derived from the
# JWT org claim - alice resolves to 'default' in DEV), so there is no organization id to
# resolve or send. The old list-and-pick-by-slug step is gone with the single-Organization
# collapse (only GET /axonia/organizations/current survives, and it is not needed here).
note "Minting a SCIM token for alice's Organization"
# expiresAt is required (a null or past expiry is refused server-side); one year out is
# harmless here since additive rotation means each run mints a fresh token anyway.
TOKEN_EXPIRES_AT="$(python3 -c 'import datetime; print((datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(days=365)).strftime("%Y-%m-%dT%H:%M:%SZ"))')"
SCIM_TOKEN="$(curl -fsS -X POST "${APP_BASE_URL}/axonia/scim-tokens" "${EDGE[@]}" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" -H 'Content-Type: application/json' \
  -d "{\"provider\":\"KEYCLOAK\",\"label\":\"local-dev-org-units\",\"expiresAt\":\"${TOKEN_EXPIRES_AT}\"}" \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["token"])')"
ok "Got SCIM token"

# provision <email> <displayName> <business_unit> <department> <team>
provision() {
  local email="$1" display="$2" bu="$3" dept="$4" team="$5"

  # SCIM enterprise names: organization=business_unit, division=department, department=team.
  local existing_id
  existing_id="$(curl -fsS -G "${APP_BASE_URL}/scim/v2/Users" "${EDGE[@]}" \
    --data-urlencode "filter=userName eq \"${email}\"" \
    -H "Authorization: Bearer ${SCIM_TOKEN}" \
    | python3 -c 'import sys,json; r=json.load(sys.stdin).get("Resources",[]); print(r[0]["id"] if r else "")')"

  if [ -n "${existing_id}" ]; then
    note "Updating ${email} (scimId ${existing_id}) → ${bu} / ${dept} / ${team}"
    curl -fsS -o /dev/null -X PATCH "${APP_BASE_URL}/scim/v2/Users/${existing_id}" "${EDGE[@]}" \
      -H "Authorization: Bearer ${SCIM_TOKEN}" -H 'Content-Type: application/scim+json' \
      -d "$(BU="$bu" DEPT="$dept" TEAM="$team" ENT="$ENT" python3 - <<'PY'
import json, os
ent = os.environ["ENT"]
print(json.dumps({
    "schemas": ["urn:ietf:params:scim:api:messages:2.0:PatchOp"],
    "Operations": [
        {"op": "replace", "path": f"{ent}:organization", "value": os.environ["BU"]},
        {"op": "replace", "path": f"{ent}:division",     "value": os.environ["DEPT"]},
        {"op": "replace", "path": f"{ent}:department",   "value": os.environ["TEAM"]},
    ],
}))
PY
)"
  else
    note "Provisioning ${email} → ${bu} / ${dept} / ${team}"
    curl -fsS -o /dev/null -X POST "${APP_BASE_URL}/scim/v2/Users" "${EDGE[@]}" \
      -H "Authorization: Bearer ${SCIM_TOKEN}" -H 'Content-Type: application/scim+json' \
      -d "$(EMAIL="$email" DISPLAY="$display" BU="$bu" DEPT="$dept" TEAM="$team" ENT="$ENT" python3 - <<'PY'
import json, os
ent = os.environ["ENT"]
email = os.environ["EMAIL"]
print(json.dumps({
    "schemas": ["urn:ietf:params:scim:schemas:core:2.0:User", ent],
    "userName": email,
    "displayName": os.environ["DISPLAY"],
    "active": True,
    "emails": [{"value": email, "type": "work", "primary": True}],
    ent: {
        "organization": os.environ["BU"],
        "division":     os.environ["DEPT"],
        "department":   os.environ["TEAM"],
    },
}))
PY
)"
  fi
  ok "${email} done"
}

provision "bob@axonia.dev"   "Bob Brandt" "Engineering" "Platform"    "Build & CI"
provision "carol@axonia.dev" "Carol Chen" "Engineering" "Reliability" "Incident Response"

cat <<EOF

$(ok "SCIM provisioning complete.")
Next: log in once as bob and carol (password '${ADMIN_PASS}') and enter an Organization
from the lobby, so their Keycloak sub attaches to the provisioned rows. A session left in
the lobby attaches nothing, and the Platform Guild roster keeps naming both of them
"Deleted member". Then open the Platform Guild community health view: cross-team reach
should read 1 business unit, 2 departments, 2 teams (2 of 2 contributors with a unit).
Tenant 'acme' (dave) stays unsynced, so its dial reads "unavailable".
EOF

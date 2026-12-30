#!/usr/bin/env bash
#
# Make the seeded users members of Keycloak Organizations, so cross-Organization
# switching can be exercised locally. This is what lets `GET /me/organizations` return
# more than one Organization for a person and the frontend switcher render a real choice.
#
# It talks to the Keycloak Admin REST API directly (mirroring seed-scim-org-units.sh's
# "real path, no DB poking" style) rather than baking Organizations into the committed
# realm export: org membership import is version-fragile across Keycloak releases, and a
# malformed block would break the whole realm import for everyone. A script is idempotent,
# explicit, and safe to re-run.
#
# What it sets up:
#   - Organization `default`  (domain axonia.dev) ← alice, bob, carol
#   - Organization `acme`     (domain acme.dev)   ← alice, dave
# alice is therefore a member of BOTH `default` and `acme` — the multi-org case.
#
# The Organization aliases are deliberately `default` and `acme` because the backend maps
# a Keycloak Organization's alias/name straight onto the axonia organization id (the RLS
# key `app.current_org`). `default` matches the DEV seed data, so alice keeps seeing the
# seeded communities/health while ALSO being offered `acme` in the switcher.
#
# Requirements: Keycloak up (compose.yaml, port 8081). curl + python3 on PATH.
# Safe to re-run (creates orgs / adds members only when absent).
#
# NOTE — this only wires *membership* (the switcher's candidate list, read by the backend
# over the Admin API). Completing an actual *switch* — Keycloak re-issuing a token whose
# active-Organization claim changes on a silent OIDC re-scope — is the remaining live-KC
# spike; see backend/docs/dev/keycloak_org_switching.md.
set -euo pipefail

KC_BASE_URL="${KC_BASE_URL:-http://localhost:8081}"
KC_REALM="${KC_REALM:-axonia-dev}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"

note() { printf '\033[36m▶ %s\033[0m\n' "$*"; }
ok()   { printf '\033[32m✓ %s\033[0m\n' "$*"; }
die()  { printf '\033[31m✗ %s\033[0m\n' "$*" >&2; exit 1; }

# Fail fast with a clear message if Keycloak is down, instead of an opaque curl/python error.
curl -fsS -o /dev/null --max-time 3 "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Start it: compose.yaml brings it up on 8081. (This script needs only Keycloak, not the app.)"

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)"; }

note "Authenticating ${KC_ADMIN_USER} against the ${KC_ADMIN_REALM} realm (admin-cli)"
ADMIN_TOKEN="$(curl -fsS -X POST \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/protocol/openid-connect/token" \
  -d grant_type=password -d client_id=admin-cli \
  -d "username=${KC_ADMIN_USER}" -d "password=${KC_ADMIN_PASS}" \
  | jget '["access_token"]')"
AUTH=(-H "Authorization: Bearer ${ADMIN_TOKEN}")
ok "Got admin token"

# user_id <username> — resolve the realm user id (the JWT sub) by exact username.
user_id() {
  curl -fsS "${AUTH[@]}" -G "${API}/users" \
    --data-urlencode "username=$1" --data-urlencode "exact=true" \
    | jget '[0]["id"]'
}

# ensure_org <alias> <name> <domain> — create the Organization if it does not exist; echo its id.
ensure_org() {
  local alias="$1" name="$2" domain="$3" id
  id="$(curl -fsS "${AUTH[@]}" -G "${API}/organizations" --data-urlencode "search=${alias}" \
    | python3 -c "import sys,json; o=[x for x in json.load(sys.stdin) if x.get('alias')=='${alias}' or x.get('name')=='${alias}']; print(o[0]['id'] if o else '')")"
  if [ -z "${id}" ]; then
    note "Creating Organization '${alias}' (domain ${domain})" >&2
    curl -fsS -o /dev/null -X POST "${API}/organizations" "${AUTH[@]}" \
      -H 'Content-Type: application/json' \
      -d "$(ALIAS="$alias" NAME="$name" DOMAIN="$domain" python3 - <<'PY'
import json, os
print(json.dumps({
    "name": os.environ["NAME"],
    "alias": os.environ["ALIAS"],
    "domains": [{"name": os.environ["DOMAIN"], "verified": False}],
}))
PY
)"
    id="$(curl -fsS "${AUTH[@]}" -G "${API}/organizations" --data-urlencode "search=${alias}" \
      | python3 -c "import sys,json; o=[x for x in json.load(sys.stdin) if x.get('alias')=='${alias}' or x.get('name')=='${alias}']; print(o[0]['id'])")"
  fi
  echo "${id}"
}

# add_member <org_id> <org_alias> <username> — add the user to the Organization if absent.
add_member() {
  local org_id="$1" org_alias="$2" username="$3" uid present
  uid="$(user_id "${username}")"
  present="$(curl -fsS "${AUTH[@]}" -G "${API}/organizations/${org_id}/members" \
    --data-urlencode "search=${username}" --data-urlencode "exact=true" \
    | python3 -c "import sys,json; m=[x for x in json.load(sys.stdin) if x.get('id')=='${uid}']; print('y' if m else '')")"
  if [ -n "${present}" ]; then
    ok "${username} already in '${org_alias}'"
    return
  fi
  # The members endpoint consumes the bare user id as the request body.
  curl -fsS -o /dev/null -X POST "${API}/organizations/${org_id}/members" "${AUTH[@]}" \
    -H 'Content-Type: application/json' --data "${uid}"
  ok "${username} → '${org_alias}'"
}

DEFAULT_ID="$(ensure_org "default" "Default" "axonia.dev")"
ACME_ID="$(ensure_org "acme" "Acme" "acme.dev")"
ok "Organizations ready: default=${DEFAULT_ID} acme=${ACME_ID}"

add_member "${DEFAULT_ID}" "default" alice
add_member "${DEFAULT_ID}" "default" bob
add_member "${DEFAULT_ID}" "default" carol
add_member "${ACME_ID}"    "acme"    alice
add_member "${ACME_ID}"    "acme"    dave

cat <<EOF

$(ok "Organization memberships seeded.")
alice is now a member of BOTH 'default' and 'acme'. Log in as alice and open the
Organization switcher: it calls GET /me/organizations and should list both. Her active
Organization stays 'default' (where the DEV seed data lives), so the app keeps working;
selecting 'acme' shows that Organization's isolated (empty) world.

Reminder: the switcher LISTS memberships today. Making a selection actually re-scope the
token (the silent OIDC re-scope) is the remaining live-Keycloak spike — see
backend/docs/dev/keycloak_org_switching.md.
EOF

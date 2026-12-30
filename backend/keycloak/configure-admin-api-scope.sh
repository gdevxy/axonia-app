#!/usr/bin/env bash
#
# Give the `axonia-svc` client Keycloak's `kc-admin-api` client scope as a default scope.
#
# Since Keycloak 26.8.2 the Admin REST API accepts only tokens carrying its audience, which the
# built-in `kc-admin-api` scope adds; only `admin-cli` and `security-admin-console` get the scope on
# upgrade. Without it every backend call to the Admin API answers 401: SSO connections, organizations,
# sessions. The realm files now declare the scope on `axonia-svc`, but the
# import is skip-if-exists, so a realm that already exists only gets it from this script.
#
# ONE-SHOT REPAIR: a realm created from today's export already carries the scope. Delete this script
# once every environment has taken it, see the one-shot list in this directory's README.
#
# Run it right after the Keycloak 26.8.2 image is live: the scope does not exist on an older server,
# and the backend's Admin API calls fail from the moment the new server starts until this has run.
#
# Usage:  KC_BASE_URL=https://<host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
#           backend/keycloak/configure-admin-api-scope.sh [realm]
#         realm defaults to `axonia`; a running local stack takes it with `axonia-dev`.
#
# KC_BASE_URL has no default, for the reason every script here gives: a reachable wrong target would
# report success while the realm meant to be fixed stayed as it was.
#
# Safe to re-run: a client that already has the scope is not written.
#
# Behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID and CF_ACCESS_CLIENT_SECRET.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"
CLIENT_ID="axonia-svc"
SCOPE="kc-admin-api"

KC_TIMEOUT="${KC_TIMEOUT:-30}"
KC_CONNECT_TIMEOUT="${KC_CONNECT_TIMEOUT:-10}"

note() { printf '\033[36m> %s\033[0m\n' "$*"; }
ok()   { printf '\033[32m+ %s\033[0m\n' "$*"; }
die()  { printf '\033[31mx %s\033[0m\n' "$*" >&2; exit 1; }

access_header_file() {
  if [ -n "${CF_ACCESS_CLIENT_ID:-}" ] && [ -n "${CF_ACCESS_CLIENT_SECRET:-}" ]; then
    printf 'header = "CF-Access-Client-Id: %s"\nheader = "CF-Access-Client-Secret: %s"\n' \
      "${CF_ACCESS_CLIENT_ID}" "${CF_ACCESS_CLIENT_SECRET}"
  fi
}

[ -n "${KC_BASE_URL:-}" ] \
  || die "KC_BASE_URL is unset or empty. Set it to the Keycloak to reconfigure, for example KC_BASE_URL=https://<keycloak-host> for production or KC_BASE_URL=http://localhost:8081 for the local compose stack."

curl -fsS -o /dev/null --max-time 5 --config <(access_header_file) \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Set KC_BASE_URL to the target deployment."

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" 2>/dev/null; }

CURL_LIMITS=(--max-time "${KC_TIMEOUT}" --connect-timeout "${KC_CONNECT_TIMEOUT}")

# Secrets go through stdin and the environment, never argv, where `ps` would show them.
note "Authenticating ${KC_ADMIN_USER} against the ${KC_ADMIN_REALM} realm (admin-cli)"
TOKEN_FORM="$(KC_ADMIN_USER="${KC_ADMIN_USER}" KC_ADMIN_PASS="${KC_ADMIN_PASS}" python3 - <<'PY'
import os, urllib.parse

print(urllib.parse.urlencode({
    "grant_type": "password",
    "client_id": "admin-cli",
    "username": os.environ["KC_ADMIN_USER"],
    "password": os.environ["KC_ADMIN_PASS"],
}))
PY
)"
ADMIN_TOKEN="$(printf '%s' "${TOKEN_FORM}" \
  | curl -fsS "${CURL_LIMITS[@]}" -X POST "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/protocol/openid-connect/token" \
      --config <(access_header_file) \
      -H 'Content-Type: application/x-www-form-urlencoded' --data-binary @- \
  | jget '["access_token"]')" \
  || die "Could not obtain an admin token from ${KC_BASE_URL} as ${KC_ADMIN_USER}. Check KC_ADMIN_USER / KC_ADMIN_PASS. Behind Cloudflare Access, set CF_ACCESS_CLIENT_ID and CF_ACCESS_CLIENT_SECRET."
ok "Got admin token"

auth_header_file() { printf 'header = "Authorization: Bearer %s"\n' "${ADMIN_TOKEN}"; access_header_file; }

kc_get() { curl -fsS "${CURL_LIMITS[@]}" "${API}$1" --config <(auth_header_file); }

scope_names() { kc_get "/clients/${CLIENT_UUID}/default-client-scopes" | python3 -c 'import json,sys; print(" ".join(s["name"] for s in json.load(sys.stdin)))'; }

CLIENT_UUID="$(kc_get "/clients?clientId=${CLIENT_ID}" | jget '[0]["id"]')" \
  || die "Realm '${KC_REALM}' has no client '${CLIENT_ID}'. Nothing was changed."

SCOPE_UUID="$(kc_get "/client-scopes" | SCOPE="${SCOPE}" python3 -c '
import json, os, sys
print(next(s["id"] for s in json.load(sys.stdin) if s["name"] == os.environ["SCOPE"]))
' 2>/dev/null)" \
  || die "Realm '${KC_REALM}' has no '${SCOPE}' client scope, so this Keycloak predates 26.8.2. Upgrade it first. Nothing was changed."

if [[ " $(scope_names) " == *" ${SCOPE} "* ]]; then
  ok "'${CLIENT_ID}' already has '${SCOPE}' as a default scope"
else
  note "Adding '${SCOPE}' to the default scopes of '${CLIENT_ID}'"
  curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT \
    "${API}/clients/${CLIENT_UUID}/default-client-scopes/${SCOPE_UUID}" --config <(auth_header_file) \
    || die "Could not add '${SCOPE}' to '${CLIENT_ID}'. Re-run, which is safe."
fi

[[ " $(scope_names) " == *" ${SCOPE} "* ]] \
  || die "Read-back of '${CLIENT_ID}' does not list '${SCOPE}' among its default scopes."
ok "'${CLIENT_ID}' default scopes: $(scope_names)"

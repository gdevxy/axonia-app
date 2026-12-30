#!/usr/bin/env bash
#
# Turn an EXISTING Keycloak realm's web client into the confidential client the edge Worker needs,
# and switch on refresh-token rotation.
#
# Why this exists alongside the committed realm export: the import strategy is skip-if-exists, so
# the client and rotation settings in axonia-realm.json configure an environment created from
# scratch and do nothing at all for one that is already running. ADR-0010's realm-as-code rule
# requires both halves: the export for new environments, this script for the ones already deployed.
#
# Without it, production keeps a PUBLIC axonia-frontend whose redirect URI is the whole origin, and
# rotation stays off - which is the exact state roadmap 0069 exists to leave behind, with a green
# build the whole way through.
#
# What it changes, and why:
#
#   the client becomes confidential (publicClient false, with a secret)
#       The browser no longer performs the code exchange; edge/src/auth.ts does, from a server, and
#       it can hold a secret. That secret is what makes a refresh token lifted out of a cookie
#       useless on its own: without client authentication the token endpoint refuses it. A public
#       client offers no such second factor, because there is nothing a public client knows.
#
#   redirectUris  https://axonia.dev/*  ->  a few exact paths, no wildcard
#       A wildcard over the whole origin was tolerable when any path could complete a login. Two
#       routes do now, and every other path is somewhere a stolen authorization code must not be
#       deliverable. Two entries are registered per origin:
#
#         /auth/callback            the OAuth callback the edge Worker answers.
#         /auth/sso-test/callback   the second OAuth callback the edge Worker answers, for the
#                                   sign-in test that walks a real brokered login through a
#                                   customer's identity provider and records whether it worked. It
#                                   deliberately establishes no session. Leaving it out fails every
#                                   sign-in test with invalid_redirect_uri after the customer's
#                                   provider has already authenticated somebody, which is the most
#                                   confusing place to fail.
#
#   webOrigins  ->  empty
#       This exists to permit cross-origin XHR from the SPA to Keycloak, and the SPA makes none any
#       more: it navigates to the edge, and the edge calls Keycloak server to server.
#
#   revokeRefreshToken  false -> true
#       Off is Keycloak's default and it means a refresh token stays valid after use: a stolen copy
#       keeps working alongside the legitimate one and nothing anywhere notices. Measured against
#       Keycloak 26.6 - a spent token was accepted a second time.
#
#   refreshTokenMaxReuse  ->  1
#       Zero is real family revocation, and it is too sharp here. Two tabs can decide to renew in
#       the same instant, both still holding the pre-rotation cookie, and under zero reuse the
#       second one ends the session for both. The browser already elects a single renewer across
#       tabs with the Web Locks API, and the shared cookie means the loser reads the rotated token
#       rather than re-spending the old one, so a genuine race is rare. One permitted reuse is the
#       margin for the case neither of those covers, and a token replayed a second time is still
#       detected - which is what theft looks like.
#
# Usage:  KC_BASE_URL=https://<host> KC_WEB_CLIENT_SECRET=<secret> APP_ORIGIN=https://axonia.dev \
#           backend/keycloak/configure-web-client.sh [realm]
#         realm defaults to `axonia`.
#
# APP_ORIGIN defaults to https://axonia.dev.
#
# APP_ORIGIN accepts several origins separated by spaces, and one redirect URI is derived from each.
# Production has exactly one. The dev realm has two, because the card form can only be exercised
# through a real hostname, so localhost and the Cloudflare tunnel both have to be able to complete a
# login:
#
#   APP_ORIGIN="http://localhost:3000 https://dev-local.axonia.dev" ... configure-web-client.sh axonia-dev
#
# KC_WEB_CLIENT_SECRET must be the SAME value as the OIDC_CLIENT_SECRET Wrangler secret of the
# `edge` Worker, which is this client's OAuth client. Generate one with `openssl rand -base64 48`, set
# it here, then `wrangler secret put OIDC_CLIENT_SECRET` in `edge/`. Rotating it means doing both
# again: between the two, every sign-in fails.
#
# KC_BASE_URL is REQUIRED and deliberately has no default. The cost of guessing wrong is asymmetric:
# a localhost default would let somebody with the compose stack up pass the reachability preflight,
# reconfigure their dev realm and read a green success log while the realm they meant to fix stayed
# broken. A missing variable is a loud, cheap failure; a silently wrong target is a quiet, expensive one.
#
# Requirements: curl + python3 on PATH, and admin credentials for the target Keycloak.
# Safe to re-run: every write is a full replace of named fields, and the script reads them back.
#
# If the target Keycloak sits behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID
# and CF_ACCESS_CLIENT_SECRET to a service token that application accepts.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"
WEB_CLIENT_ID="axonia-frontend"

APP_ORIGIN="${APP_ORIGIN:-https://axonia.dev}"

# Must stay in step with axonia-realm.json / axonia-dev-realm.json, which RealmSessionPolicyTest
# pins to the same values.
REFRESH_TOKEN_MAX_REUSE="${REFRESH_TOKEN_MAX_REUSE:-1}"

# The sign-in test's callback. Nothing in axonia-realm.json can substitute for registering it here:
# --import-realm is skip-if-exists, so the entry there configures a realm created from scratch and does
# nothing at all for one already running.
SSO_TEST_PATH="/auth/sso-test/callback"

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
  || die "KC_BASE_URL is unset or empty. Set it to the Keycloak you actually mean to reconfigure, for example KC_BASE_URL=https://<keycloak-host> for production or KC_BASE_URL=http://localhost:8081 for the local compose stack. There is no default on purpose: this script repairs deployed realms, and a wrong-but-reachable target would report success while the realm you meant to fix stayed broken."

[ -n "${KC_WEB_CLIENT_SECRET:-}" ] \
  || die "KC_WEB_CLIENT_SECRET is unset or empty. It must match the edge Worker's OIDC_CLIENT_SECRET exactly, or every sign-in fails at the token exchange. Generate one with 'openssl rand -base64 48'."

for origin in ${APP_ORIGIN}; do
  case "${origin}" in
    https://*|http://localhost:*) ;;
    *) die "APP_ORIGIN must hold https origins (or http://localhost:<port> for local work), got '${origin}'. The redirect URIs are built from it, and Keycloak will happily accept one that no browser can ever reach." ;;
  esac
done

case "${REFRESH_TOKEN_MAX_REUSE}" in
  ''|*[!0-9]*) die "REFRESH_TOKEN_MAX_REUSE must be a whole number, got '${REFRESH_TOKEN_MAX_REUSE}'." ;;
esac

# Joined the way Keycloak wants each: redirect URIs are a JSON array, post-logout patterns (below)
# are a single "##"-separated string.
REDIRECT_URIS="$(for origin in ${APP_ORIGIN}; do
  printf '%s/auth/callback\n' "${origin}"
  printf '%s%s\n' "${origin}" "${SSO_TEST_PATH}"
done)"

curl -fsS -o /dev/null --max-time 5 --config <(access_header_file) \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Set KC_BASE_URL to the target deployment."

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" 2>/dev/null; }

# Secrets travel on stdin or through the environment, never through process arguments: anything in
# a command's argv is readable with `ps -o args=` by any process on the host while it runs.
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
  | curl -fsS -X POST "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/protocol/openid-connect/token" \
      --config <(access_header_file) \
      -H 'Content-Type: application/x-www-form-urlencoded' --data-binary @- \
  | jget '["access_token"]')" \
  || die "Could not obtain an admin token from ${KC_BASE_URL} as ${KC_ADMIN_USER}. Check KC_ADMIN_USER / KC_ADMIN_PASS and that the admin-cli client is enabled on the ${KC_ADMIN_REALM} realm. If this Keycloak sits behind a Cloudflare Access application, its redirect to a login page arrives here as an empty token rather than as an error: set CF_ACCESS_CLIENT_ID and CF_ACCESS_CLIENT_SECRET to a service token that application accepts."
ok "Got admin token"

auth_header_file() { printf 'header = "Authorization: Bearer %s"\n' "${ADMIN_TOKEN}"; access_header_file; }

# ---------------------------------------------------------------------------------------------
# 1. Rotation, at the realm.
# ---------------------------------------------------------------------------------------------
# PUT only the two fields. `RepresentationToModel.updateRealm` applies non-null fields only, so a
# partial representation leaves every setting it omits untouched - verified against Keycloak 26.6.
# A read-modify-write round trip would
# materialize defaults the realm never had, which is silent drift against the committed export.
note "Switching on refresh-token rotation for realm '${KC_REALM}'"
printf '{"revokeRefreshToken": true, "refreshTokenMaxReuse": %s}' "${REFRESH_TOKEN_MAX_REUSE}" \
  | curl -fsS -o /dev/null -X PUT "${API}" \
      --config <(auth_header_file) \
      -H 'Content-Type: application/json' --data-binary @- \
  || die "Could not update realm '${KC_REALM}' at ${KC_BASE_URL}. Check that the realm exists and that ${KC_ADMIN_USER} has manage-realm on it. Nothing was changed."

# ---------------------------------------------------------------------------------------------
# 2. The client itself.
# ---------------------------------------------------------------------------------------------
note "Locating client '${WEB_CLIENT_ID}'"
CLIENT_UUID="$(curl -fsS "${API}/clients?clientId=${WEB_CLIENT_ID}" --config <(auth_header_file) \
  | jget '[0]["id"]')" \
  || die "No client '${WEB_CLIENT_ID}' in realm '${KC_REALM}'. This script reconfigures an existing client; it does not create one."
ok "Found ${WEB_CLIENT_ID} (${CLIENT_UUID})"

# The secret rides through the environment rather than being interpolated into the JSON here, so it
# never appears in this script's own argv or in a shell trace.
CLIENT_PAYLOAD="$(KC_WEB_CLIENT_SECRET="${KC_WEB_CLIENT_SECRET}" REDIRECT_URIS="${REDIRECT_URIS}" \
  APP_ORIGIN="${APP_ORIGIN}" python3 - <<'PY'
import json, os

print(json.dumps({
    "publicClient": False,
    "secret": os.environ["KC_WEB_CLIENT_SECRET"],
    "standardFlowEnabled": True,
    "serviceAccountsEnabled": False,
    "redirectUris": os.environ["REDIRECT_URIS"].split(),
    "webOrigins": [],
    "attributes": {
        # PKCE stays required even though the client is confidential now. The two defend different
        # things: the secret proves who is exchanging the code, PKCE proves it is the same party
        # that asked for it.
        "pkce.code.challenge.method": "S256",
        "post.logout.redirect.uris": "##".join(
            origin + "/*" for origin in os.environ["APP_ORIGIN"].split()),
    },
}))
PY
)"

note "Making ${WEB_CLIENT_ID} confidential, admitting only exact paths on: ${APP_ORIGIN}"
printf '%s' "${CLIENT_PAYLOAD}" \
  | curl -fsS -o /dev/null -X PUT "${API}/clients/${CLIENT_UUID}" \
      --config <(auth_header_file) \
      -H 'Content-Type: application/json' --data-binary @- \
  || die "Could not update client '${WEB_CLIENT_ID}'. Check that ${KC_ADMIN_USER} has manage-clients on realm '${KC_REALM}'. The realm's rotation settings were already written; re-run once the permission is fixed."

# ---------------------------------------------------------------------------------------------
# 3. Read both back.
# ---------------------------------------------------------------------------------------------
# A silent no-op is the failure mode this whole script exists to prevent, so a 204 is not taken as
# proof of anything.
note "Reading the realm and the client back"
REALM_JSON="$(curl -fsS "${API}" --config <(auth_header_file))" \
  || die "Could not read realm '${KC_REALM}' back. The update may well have landed; re-run to confirm."
CLIENT_JSON="$(curl -fsS "${API}/clients/${CLIENT_UUID}" --config <(auth_header_file))" \
  || die "Could not read client '${WEB_CLIENT_ID}' back. The update may well have landed; re-run to confirm."

REALM_JSON="${REALM_JSON}" CLIENT_JSON="${CLIENT_JSON}" REDIRECT_URIS="${REDIRECT_URIS}" \
  REFRESH_TOKEN_MAX_REUSE="${REFRESH_TOKEN_MAX_REUSE}" python3 - <<'PY' \
  || die "Realm '${KC_REALM}' did not come back carrying the settings that were just written."
import json, os, sys

realm = json.loads(os.environ["REALM_JSON"])
client = json.loads(os.environ["CLIENT_JSON"])
redirect = os.environ["REDIRECT_URIS"].split()
max_reuse = int(os.environ["REFRESH_TOKEN_MAX_REUSE"])
problems = []

if realm.get("revokeRefreshToken") is not True:
    problems.append("revokeRefreshToken is %r, expected True" % realm.get("revokeRefreshToken"))
if realm.get("refreshTokenMaxReuse") != max_reuse:
    problems.append("refreshTokenMaxReuse is %r, expected %d" % (realm.get("refreshTokenMaxReuse"), max_reuse))
if client.get("publicClient") is not False:
    problems.append("the client is still public, so it holds no secret and a leaked refresh token is enough on its own")
if sorted(client.get("redirectUris") or []) != sorted(redirect):
    problems.append("redirectUris is %r, expected exactly %r" % (client.get("redirectUris"), redirect))
if client.get("webOrigins"):
    problems.append("webOrigins is %r, expected empty: the browser no longer calls Keycloak" % (client.get("webOrigins"),))

if problems:
    print("\n".join("  " + p for p in problems), file=sys.stderr)
    sys.exit(1)

print("  rotation on, max reuse = %d" % max_reuse)
print("  %s is confidential, redirect URIs = %s" % (client.get("clientId"), ", ".join(redirect)))
PY

# The secret is checked separately, through the endpoint that returns it, because a client
# representation masks it. This is the one field whose being wrong breaks every sign-in with an
# error that names neither this script nor the Worker.
note "Confirming the client secret matches what was set"
LIVE_SECRET="$(curl -fsS "${API}/clients/${CLIENT_UUID}/client-secret" --config <(auth_header_file) \
  | jget '["value"]')" \
  || die "Could not read the client secret back for '${WEB_CLIENT_ID}'."
[ "${LIVE_SECRET}" = "${KC_WEB_CLIENT_SECRET}" ] \
  || die "The realm's client secret is not the value that was just written. Keycloak may have regenerated it; re-run, and make sure the edge Worker's OIDC_CLIENT_SECRET is set to the same value."
ok "Client secret matches"

cat <<EOF

$(ok "Done.")

  The edge Worker is the OAuth client for '${WEB_CLIENT_ID}' and must hold the SAME secret, or every
  sign-in fails at the token exchange:

      cd edge && wrangler secret put OIDC_CLIENT_SECRET

  and a sealing key, which is separate and never leaves that Worker:

      openssl rand -base64 32 | tr '+/' '-_' | tr -d '=' | wrangler secret put SESSION_COOKIE_KEY

  Rotating SESSION_COOKIE_KEY signs everybody out: a cookie sealed under the old key no longer
  opens. That is blunt, but it is a genuine "end every session everywhere" lever.
EOF

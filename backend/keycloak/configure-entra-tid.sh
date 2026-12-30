#!/usr/bin/env bash
#
# Make an EXISTING Keycloak realm carry the Entra directory id through to axonia's access token:
# the `entra_tid` declarative user-profile attribute, and the `entra-tid` protocol mapper on the
# `axonia-frontend` client that emits it as a claim.
#
# Why this exists alongside the committed realm export: `backend/keycloak/Dockerfile` starts
# Keycloak with `--import-realm`, and the import strategy is skip-if-exists. Anything added to
# `axonia-realm.json` after a realm was created from that file is never applied to that realm.
# `backend/keycloak/README.md`'s rule is that structural changes (clients, roles, mappers, user
# profile) are made by a committed idempotent script run against the Admin API, never by the export
# alone; this script is that script for the Entra directory id, the same way
# `configure-identity-provider-mapper.sh` is for the `identity-provider` mapper.
#
# What breaks without it: `EntraTenantProof` proves that an Organization owns the Microsoft
# directory its SSO connection names by comparing the connection's aadTenantId against the `tid`
# Microsoft actually issued the sign-in token for. That `tid` reaches axonia only if BOTH halves are
# in place - the broker mapper writes it into the `entra_tid` user attribute (that half the product
# reconciles itself on every connection upsert, so it needs nothing here), and this client mapper
# puts the attribute into the token. Keycloak also silently discards an import into an attribute the
# declarative user profile does not declare, so the profile half is not optional either. With either
# half missing, no Entra tenant is ever proved, and every Microsoft Graph read - group discovery and
# avatar photo sync - stays off for every customer, with no error anywhere to flag it.
#
# Both pieces are read out of `axonia-realm.json` rather than retyped here, so the export and the
# deployed realm can never drift.
#
# Usage:  KC_BASE_URL=https://<host> backend/keycloak/configure-entra-tid.sh [realm]
#         realm defaults to `axonia`.
#
# KC_BASE_URL is REQUIRED and deliberately has no default, for the reason
# `configure-identity-provider-mapper.sh` sets out: a wrong-but-reachable target reports success
# while the realm that needed fixing stays broken.
#
# Requirements: curl + python3 on PATH, and admin credentials for the target Keycloak.
# Safe to re-run: creates what is absent, updates what is present, and leaves every other protocol
# mapper and every other user-profile attribute exactly as it found them.
#
# If the target Keycloak sits behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID
# and CF_ACCESS_CLIENT_SECRET to a service token that application accepts. Left unset, nothing
# about this script changes.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"

CLIENT_ID="axonia-frontend"
MAPPER_NAME="entra-tid"
ATTRIBUTE_NAME="entra_tid"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REALM_FILE="${SCRIPT_DIR}/axonia-realm.json"

note() { printf '\033[36m> %s\033[0m\n' "$*"; }
ok()   { printf '\033[32m+ %s\033[0m\n' "$*"; }
die()  { printf '\033[31mx %s\033[0m\n' "$*" >&2; exit 1; }

# Cloudflare Access service token, for a KC_BASE_URL that sits behind an Access application.
# Sent on every call below when both variables are set, and omitted entirely when either one is not,
# so a local compose stack and an ungated deployment are reached exactly as before.
#
# The alternative was a standing Cloudflare IP exception list holding whichever address a maintainer
# happens to be on. That is a permanent hole, maintained by hand, that widens every time somebody
# works from a new network; a service token is scoped to one Access application and revoked in one
# click.
#
# The secret rides in a curl config file on a /dev/fd path for the same reason the admin password
# and the bearer token below do: anything in argv is readable with `ps -o args=` by any other
# process on the host, for as long as the command runs.
access_header_file() {
  if [ -n "${CF_ACCESS_CLIENT_ID:-}" ] && [ -n "${CF_ACCESS_CLIENT_SECRET:-}" ]; then
    printf 'header = "CF-Access-Client-Id: %s"\nheader = "CF-Access-Client-Secret: %s"\n' \
      "${CF_ACCESS_CLIENT_ID}" "${CF_ACCESS_CLIENT_SECRET}"
  fi
}

[ -n "${KC_BASE_URL:-}" ] \
  || die "KC_BASE_URL is unset or empty. Set it to the Keycloak you actually mean to reconfigure, for example KC_BASE_URL=https://<keycloak-host> for production or KC_BASE_URL=http://localhost:8081 for the local compose stack. There is no default on purpose: this script repairs deployed realms, and a wrong-but-reachable target would report success while the realm you meant to fix stayed broken."

[ -f "${REALM_FILE}" ] \
  || die "Realm export not found at ${REALM_FILE}. This script reads both the mapper and the user-profile attribute out of axonia-realm.json rather than retyping them, so it must run from a checkout that has that file next to it."

# Fail fast with a clear message if Keycloak is down, instead of an opaque curl/python error.
curl -fsS -o /dev/null --max-time 5 --config <(access_header_file) \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Set KC_BASE_URL to the target deployment."

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
# stderr is dropped so a non-JSON error body (a 400 from a wrong admin password, say)
# fails with the explanatory die below rather than a python traceback on top of it.
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" 2>/dev/null; }

MAPPER_JSON="$(REALM_FILE="${REALM_FILE}" CLIENT_ID="${CLIENT_ID}" MAPPER_NAME="${MAPPER_NAME}" python3 - <<'PY'
import json, os, sys

with open(os.environ["REALM_FILE"], encoding="utf-8") as f:
    realm = json.load(f)

client = next((c for c in realm["clients"] if c.get("clientId") == os.environ["CLIENT_ID"]), None)
if client is None:
    sys.exit(f"client '{os.environ['CLIENT_ID']}' not found in {os.environ['REALM_FILE']}")

mapper = next((m for m in client.get("protocolMappers", []) if m.get("name") == os.environ["MAPPER_NAME"]), None)
if mapper is None:
    sys.exit(f"mapper '{os.environ['MAPPER_NAME']}' not found on client '{os.environ['CLIENT_ID']}' in {os.environ['REALM_FILE']}")

print(json.dumps(mapper))
PY
)" || die "Could not read the '${MAPPER_NAME}' mapper for client '${CLIENT_ID}' out of ${REALM_FILE}: ${MAPPER_JSON}"

ATTRIBUTE_JSON="$(REALM_FILE="${REALM_FILE}" ATTRIBUTE_NAME="${ATTRIBUTE_NAME}" python3 - <<'PY'
import json, os, sys

with open(os.environ["REALM_FILE"], encoding="utf-8") as f:
    realm = json.load(f)

provider = realm["components"]["org.keycloak.userprofile.UserProfileProvider"][0]
profile = json.loads(provider["config"]["kc.user.profile.config"][0])
attribute = next((a for a in profile["attributes"] if a.get("name") == os.environ["ATTRIBUTE_NAME"]), None)
if attribute is None:
    sys.exit(f"user-profile attribute '{os.environ['ATTRIBUTE_NAME']}' not found in {os.environ['REALM_FILE']}")

print(json.dumps(attribute))
PY
)" || die "Could not read the '${ATTRIBUTE_NAME}' user-profile attribute out of ${REALM_FILE}: ${ATTRIBUTE_JSON}"

# Secrets travel on stdin or through the environment, never through process arguments:
# anything in a command's argv is readable with `ps -o args=` by any process on the host
# for as long as that command runs.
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

# curl reads the bearer token from a config file handed in via process substitution: `<(...)`
# gives curl a /dev/fd path, not a real file, so the token never touches disk, and the `printf`
# that builds it is a bash builtin, so it forks no process and the token never appears in any
# process's argv either.
auth_header_file() { printf 'header = "Authorization: Bearer %s"\n' "${ADMIN_TOKEN}"; access_header_file; }

# ── 1. The declarative user profile ───────────────────────────────────────────
# Done FIRST. Keycloak drops a broker import into an undeclared attribute without an error, so a
# realm that had the mapper but not the attribute would emit an empty claim and read as working.

note "Reading the declarative user profile of realm '${KC_REALM}'"
LIVE_PROFILE="$(curl -fsS "${API}/users/profile" --config <(auth_header_file))" \
  || die "Could not read the user profile of realm '${KC_REALM}' at ${KC_BASE_URL}. Check that the realm exists and that ${KC_ADMIN_USER} has view-realm on it."

# Only this one attribute is touched: the live profile is merged rather than replaced, so an
# attribute somebody added out of band survives, and re-running changes nothing once it matches.
# The live profile travels through the environment, not a pipe. `python3 - <<'PY'` already spends
# stdin on the program itself, so a piped body reaches json.load as EOF and the merge dies on an
# empty string - which is exactly what this block did, on every realm, from the day it was written.
# Section 3's read-back names the same trap and avoids it; this block did not.
MERGED_PROFILE="$(LIVE_PROFILE="${LIVE_PROFILE}" \
  ATTRIBUTE_JSON="${ATTRIBUTE_JSON}" ATTRIBUTE_NAME="${ATTRIBUTE_NAME}" python3 - <<'PY'
import json, os

profile = json.loads(os.environ["LIVE_PROFILE"])
wanted = json.loads(os.environ["ATTRIBUTE_JSON"])
attributes = profile.setdefault("attributes", [])

for index, attribute in enumerate(attributes):
    if attribute.get("name") == os.environ["ATTRIBUTE_NAME"]:
        attributes[index] = wanted
        break
else:
    attributes.append(wanted)

print(json.dumps(profile))
PY
)" || die "Could not merge the '${ATTRIBUTE_NAME}' attribute into the live user profile. Nothing was changed."

printf '%s' "${MERGED_PROFILE}" \
  | curl -fsS -o /dev/null -X PUT "${API}/users/profile" \
      --config <(auth_header_file) -H 'Content-Type: application/json' --data-binary @- \
  || die "Could not write the user profile of realm '${KC_REALM}'. Nothing was changed."
ok "User-profile attribute '${ATTRIBUTE_NAME}' is declared on realm '${KC_REALM}'"

# ── 2. The client protocol mapper ─────────────────────────────────────────────

note "Looking up client '${CLIENT_ID}' on realm '${KC_REALM}'"
CLIENT_UUID="$(curl -fsS -G "${API}/clients" --data-urlencode "clientId=${CLIENT_ID}" \
    --config <(auth_header_file) \
  | jget '[0]["id"]')" \
  || die "Could not look up client '${CLIENT_ID}' on realm '${KC_REALM}' at ${KC_BASE_URL}. Check that the realm exists and that ${KC_ADMIN_USER} has view-clients on it."
[ -n "${CLIENT_UUID}" ] && [ "${CLIENT_UUID}" != "None" ] \
  || die "Client '${CLIENT_ID}' does not exist on realm '${KC_REALM}' at ${KC_BASE_URL}. Nothing to attach the mapper to."
ok "Found client '${CLIENT_ID}' (${CLIENT_UUID})"

MAPPERS_API="${API}/clients/${CLIENT_UUID}/protocol-mappers/models"

EXISTING_MAPPER_ID="$(curl -fsS "${MAPPERS_API}" --config <(auth_header_file) \
  | MAPPER_NAME="${MAPPER_NAME}" python3 -c '
import json, os, sys
mappers = json.load(sys.stdin)
match = next((m for m in mappers if m.get("name") == os.environ["MAPPER_NAME"]), None)
print(match["id"] if match else "")
')" \
  || die "Could not list protocol mappers for client '${CLIENT_ID}' on realm '${KC_REALM}'."

if [ -n "${EXISTING_MAPPER_ID}" ]; then
  note "Updating existing '${MAPPER_NAME}' mapper (${EXISTING_MAPPER_ID}) on client '${CLIENT_ID}'"
  UPDATE_PAYLOAD="$(printf '%s' "${MAPPER_JSON}" | python3 -c '
import json, sys
mapper = json.load(sys.stdin)
mapper["id"] = sys.argv[1]
print(json.dumps(mapper))
' "${EXISTING_MAPPER_ID}")"
  printf '%s' "${UPDATE_PAYLOAD}" \
    | curl -fsS -o /dev/null -X PUT "${MAPPERS_API}/${EXISTING_MAPPER_ID}" \
        --config <(auth_header_file) -H 'Content-Type: application/json' --data-binary @- \
    || die "Could not update the '${MAPPER_NAME}' mapper on client '${CLIENT_ID}'. The user-profile attribute is in place; the mapper is not."
  ok "Mapper '${MAPPER_NAME}' updated on client '${CLIENT_ID}'"
else
  note "Creating '${MAPPER_NAME}' mapper on client '${CLIENT_ID}'"
  printf '%s' "${MAPPER_JSON}" \
    | curl -fsS -o /dev/null -X POST "${MAPPERS_API}" \
        --config <(auth_header_file) -H 'Content-Type: application/json' --data-binary @- \
    || die "Could not create the '${MAPPER_NAME}' mapper on client '${CLIENT_ID}'. The user-profile attribute is in place; the mapper is not."
  ok "Mapper '${MAPPER_NAME}' created on client '${CLIENT_ID}'"
fi

# ── 3. Read both halves back ──────────────────────────────────────────────────
# Rather than trusting two 2xx responses. Neither piece is a secret, so both come back from a GET
# unmasked, and an assertion here is what turns "the requests succeeded" into "the realm now says
# what was meant". A silent no-op is precisely this script's failure mode: nothing downstream of a
# missing mapper reports anything, Graph simply stays off forever.

note "Reading realm '${KC_REALM}' back"
# Both representations travel through the environment, not a pipe: `python3 - <<'PY'` already spends
# stdin on the script itself, so a piped body would never reach json.load.
LIVE_PROFILE="$(curl -fsS "${API}/users/profile" --config <(auth_header_file))" \
  || die "Could not read the user profile of realm '${KC_REALM}' back. The writes may well have landed; re-run to confirm."
LIVE_MAPPERS="$(curl -fsS "${MAPPERS_API}" --config <(auth_header_file))" \
  || die "Could not read the protocol mappers of client '${CLIENT_ID}' back. The writes may well have landed; re-run to confirm."

LIVE_PROFILE="${LIVE_PROFILE}" LIVE_MAPPERS="${LIVE_MAPPERS}" \
  ATTRIBUTE_NAME="${ATTRIBUTE_NAME}" MAPPER_NAME="${MAPPER_NAME}" python3 - <<'PY' \
  || die "Realm '${KC_REALM}' did not come back carrying both halves. The Entra directory id will NOT reach axonia, so no tenant can be proved and Microsoft Graph stays off."
import json, os, sys

attribute_name = os.environ["ATTRIBUTE_NAME"]
mapper_name = os.environ["MAPPER_NAME"]
problems = []

attributes = json.loads(os.environ["LIVE_PROFILE"]).get("attributes", [])
attribute = next((a for a in attributes if a.get("name") == attribute_name), None)
if attribute is None:
    problems.append("user profile does not declare '%s'" % attribute_name)

mappers = json.loads(os.environ["LIVE_MAPPERS"])
mapper = next((m for m in mappers if m.get("name") == mapper_name), None)
if mapper is None:
    problems.append("client carries no '%s' protocol mapper" % mapper_name)
else:
    config = mapper.get("config") or {}
    # The three keys that decide whether the claim reaches axonia at all. A mapper reading the wrong
    # attribute, or writing a claim name the backend does not read, is indistinguishable from an
    # absent one at runtime and is the more likely mistake.
    for key, expected in (("user.attribute", attribute_name), ("claim.name", attribute_name),
                          ("access.token.claim", "true")):
        if config.get(key) != expected:
            problems.append("mapper '%s' has %s = %r, expected %r" % (mapper_name, key, config.get(key), expected))

if problems:
    print("\n".join("  " + p for p in problems), file=sys.stderr)
    sys.exit(1)

print("  user profile declares '%s'" % attribute_name)
print("  client mapper '%s' emits it as the '%s' access-token claim" % (mapper_name, attribute_name))
PY
ok "Both halves confirmed on realm '${KC_REALM}'"

cat <<EOF

$(ok "Done.")
Verify from the admin console: Realm settings -> User profile lists '${ATTRIBUTE_NAME}', and
Clients -> ${CLIENT_ID} -> Client scopes -> Dedicated scopes -> Mappers lists '${MAPPER_NAME}'.

The third piece is the product's own: every Entra OIDC connection needs the 'entra-tid-importer'
broker mapper, which axonia reconciles onto the identity provider on each connection upsert. A
connection created before that importer existed picks it up the next time it is saved, so an Entra
connection whose directory has never been proved should be opened and saved once. Until all three
are in place, and a member of that directory has signed in, Microsoft Graph group discovery and
avatar sync stay off for that connection, which is the safe direction: an unproved directory is one
nobody has shown the Organization owns.

Entra SAML connections need nothing here either: the same user-profile attribute and the same client
mapper carry their directory id, and axonia reconciles a SAML 'entra-tid-importer' onto each one at
save, exactly as for OIDC. Whether the value proves anything is decided by the connection's recorded
trust root: only a connection whose certificates Keycloak downloads from the federation-metadata
address axonia derives counts, and one resting on a pasted certificate is refused. An Entra SAML
connection saved before this existed should be opened and saved once.
EOF

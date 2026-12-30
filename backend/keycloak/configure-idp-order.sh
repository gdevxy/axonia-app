#!/usr/bin/env bash
#
# Give every realm-level identity provider a `guiOrder`, so the login buttons come out in one fixed
# order on every sign-in screen.
#
# Keycloak sorts the buttons by `guiOrder` alone. Without one, the order is whatever the model layer
# returns: alphabetical by alias on the username step, and on the password step a HashSet out of
# InfinispanIdentityProviderStorageProvider.getForLogin, so the same buttons swap places between the
# two steps. The realm files now declare the order, but the import is skip-if-exists, so a realm that
# already exists only gets it from this script.
#
# ONE-SHOT REPAIR: a realm created from today's export already carries the order. Delete this script
# once every environment has taken it, see the one-shot list in this directory's README.
#
# Writes `config.guiOrder` and nothing else. The Admin API has no PATCH for a provider, so each one is
# read, given the key, and PUT back whole; the masked `**********` client secret travels through
# untouched (measured safe on this Keycloak, see backfill-connection-marker.sh). The read-back then
# proves every provider is field-for-field what it was, apart from `config.guiOrder`.
#
# Usage:  KC_BASE_URL=https://<host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
#           backend/keycloak/configure-idp-order.sh [realm]
#         realm defaults to `axonia`.
#         IDP_ORDER lists the aliases in button order, default "google github". An alias the realm does
#         not have is skipped. The local dev realm also carries the customer-acme fixtures:
#           IDP_ORDER="google github customer-acme customer-acme-saml" KC_BASE_URL=http://localhost:8081 \
#             backend/keycloak/configure-idp-order.sh axonia-dev
#
# KC_BASE_URL has no default, for the reason every script here gives: a reachable wrong target would
# report success while the realm meant to be fixed stayed as it was.
#
# Safe to re-run: a provider already at its position is not written.
#
# Behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID and CF_ACCESS_CLIENT_SECRET.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"
IDP_ORDER="${IDP_ORDER:-google github}"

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
urlenc() { python3 -c 'import sys,urllib.parse; print(urllib.parse.quote(sys.argv[1], safe=""))' "$1"; }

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

# ---------------------------------------------------------------------------------------------
# 1. Snapshot every provider, for the unchanged-field proof in step 3.
# ---------------------------------------------------------------------------------------------
note "Reading identity providers of realm '${KC_REALM}'"
BEFORE_JSON="$(kc_get "/identity-provider/instances")" \
  || die "Could not list identity providers of realm '${KC_REALM}'. Nothing was changed."

# ---------------------------------------------------------------------------------------------
# 2. Set each listed provider's guiOrder to its position, 1-based.
# ---------------------------------------------------------------------------------------------
POSITION=0
for ALIAS in ${IDP_ORDER}; do
  POSITION=$((POSITION + 1))

  PROVIDER_JSON="$(kc_get "/identity-provider/instances/$(urlenc "${ALIAS}")" 2>/dev/null)" || {
    note "Realm '${KC_REALM}' has no provider '${ALIAS}', skipping position ${POSITION}"
    continue
  }

  CURRENT="$(printf '%s' "${PROVIDER_JSON}" | python3 -c '
import json, sys
rep = json.load(sys.stdin)
if rep.get("organizationLinks"):
    print("ORG_LINKED")
else:
    print((rep.get("config") or {}).get("guiOrder", ""))
')" || die "Could not read provider '${ALIAS}'. Nothing was changed for it."

  [ "${CURRENT}" != "ORG_LINKED" ] \
    || die "'${ALIAS}' belongs to an Organization, so it is a customer connection, not a realm-level button. Take it out of IDP_ORDER."

  if [ "${CURRENT}" = "${POSITION}" ]; then
    ok "'${ALIAS}' already has guiOrder ${POSITION}"
    continue
  fi

  printf '%s' "${PROVIDER_JSON}" \
    | GUI_ORDER="${POSITION}" python3 -c '
import json, os, sys
rep = json.load(sys.stdin)
rep.setdefault("config", {})["guiOrder"] = os.environ["GUI_ORDER"]
json.dump(rep, sys.stdout)
' \
    | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT "${API}/identity-provider/instances/$(urlenc "${ALIAS}")" \
        --config <(auth_header_file) \
        -H 'Content-Type: application/json' --data-binary @- \
    || die "Could not PUT guiOrder onto '${ALIAS}'. Re-run, which is safe."
  ok "'${ALIAS}' guiOrder ${CURRENT:-unset} -> ${POSITION}"
done

# ---------------------------------------------------------------------------------------------
# 3. Read back: listed providers at their positions, every visible realm-level button ordered, and
#    no provider changed in any field but config.guiOrder.
# ---------------------------------------------------------------------------------------------
note "Reading every identity provider back"
AFTER_JSON="$(kc_get "/identity-provider/instances")" \
  || die "Could not read the identity providers back. The writes above may have landed; re-run to find out."

BEFORE_JSON="${BEFORE_JSON}" AFTER_JSON="${AFTER_JSON}" IDP_ORDER="${IDP_ORDER}" \
  python3 - <<'PY' || die "Realm '${KC_REALM}' did not come back as intended."
import json, os, sys

def by_alias(raw):
    return {p["alias"]: p for p in json.loads(raw)}

def without_order(rep):
    rep = json.loads(json.dumps(rep))
    (rep.get("config") or {}).pop("guiOrder", None)
    return rep

before = by_alias(os.environ["BEFORE_JSON"])
after = by_alias(os.environ["AFTER_JSON"])
wanted = {a: str(i) for i, a in enumerate(os.environ["IDP_ORDER"].split(), start=1)}
problems = []

if set(before) != set(after):
    problems.append("provider set changed: before %s, after %s" % (sorted(before), sorted(after)))

for alias, rep in after.items():
    order = (rep.get("config") or {}).get("guiOrder")
    if alias in before and without_order(before[alias]) != without_order(rep):
        problems.append("%r changed in a field other than config.guiOrder" % alias)
    if alias in wanted and order != wanted[alias]:
        problems.append("%r has guiOrder %r, expected %r" % (alias, order, wanted[alias]))
    shown = rep.get("enabled") and not rep.get("hideOnLogin") and not rep.get("linkOnly")
    if shown and not rep.get("organizationLinks") and not order:
        problems.append("%r is a realm-level login button with no guiOrder, so its place is still "
                        "arbitrary; add it to IDP_ORDER" % alias)

if problems:
    print("\n".join("  " + p for p in problems), file=sys.stderr)
    sys.exit(1)

buttons = sorted((int(p["config"]["guiOrder"]), a) for a, p in after.items() if (p.get("config") or {}).get("guiOrder"))
print("  %d provider(s) unchanged apart from guiOrder; order: %s"
      % (len(after), ", ".join("%s=%d" % (a, o) for o, a in buttons)))
PY

ok "Done. Realm '${KC_REALM}' shows its login buttons in the order: ${IDP_ORDER}"

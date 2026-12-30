#!/usr/bin/env bash
#
# Install roadmap 0074's first-broker-login flow on an EXISTING Keycloak realm, and bind it at realm
# level so every brokered connection - the ones already live included - runs it.
#
# What it builds: a copy of Keycloak's built-in `first broker login` named `axonia first broker
# login`, with axonia's two linking authenticators added to its "User creation or linking" subflow as
# the FIRST TWO ALTERNATIVES, ahead of `idp-create-user-if-unique`. That ordering is the whole
# behaviour, and the order BETWEEN the two is part of it:
#
#   1. `axonia-sibling-link` keys on the upstream SUBJECT, never reads an address, and never leaves
#      the connection it arrived on. Where it can answer at all it is the stronger answer, so it goes
#      first: a member arriving on a second alias of a connection they already federated through is
#      linked to the person they already are.
#   2. `axonia-succession-link` keys on an ADDRESS, only inside a window a customer opened on the
#      connection, and only for somebody who already holds a federated identity on an alias of the
#      predecessor connection. That is how a member survives their company moving to a new IdP.
#   3. `idp-create-user-if-unique`, the built-in step this flow has always ended at, creates a brand
#      new local user for any arrival neither of the two recognised. It has to stay last: once it has
#      run there is no returning member left to link.
#
# Why this exists alongside the committed realm export: the import strategy is skip-if-exists, so a
# flow declared in axonia-realm.json would configure a realm created from scratch and do nothing at
# all for one that is already running. ADR-0010's realm-as-code rule requires both halves: the export
# for new environments, this script for the ones already deployed.
#
# Why it is PERMANENT, not a one-shot repair like the entries in this directory's README: the export
# half cannot do this job even for a brand new environment. A realm file can declare a flow, but it
# cannot register the authenticators that flow names - they exist only because the jar built from
# keycloak/extension/ is on that server's provider path, which is a property of the image and not of
# any realm. So a realm created from scratch tomorrow needs this script exactly as much as one
# that is already running. It is part of standing a realm up, not part of repairing one, and
# it is not deleted after a rollout the way the repairs in the README are.
#
# Why it is a script and not backend code: Keycloak's flow management endpoints require the
# `manage-realm` role. Roadmap 0072 deliberately narrowed axonia's service account to seven specific
# roles and dropped `manage-realm`, so that a compromised backend cannot rewrite authentication. That
# stays dropped. Flow surgery is therefore an operator action carried out with admin credentials, in
# the same family as configure-web-client.sh and the departed configure-service-account-roles.sh.
#
# Why binding at REALM level rather than writing the flow onto each provider - this is what makes the
# rollout additive, and it was measured on Keycloak 26.7.3 rather than assumed:
#
#   An identity provider created the way KeycloakIdentityBrokerAdapter creates one - alias,
#   providerId, displayName, enabled, hideOnLogin, config, and nothing else - comes back from a 201
#   with no `firstBrokerLoginFlowAlias` key at all. Not an empty string, absent. Keycloak then falls
#   back to the realm's `firstBrokerLoginFlow` at authentication time.
#
#   So every customer connection that already exists picks the new flow up the instant the
#   realm is rebound, with zero writes against customer configuration and no per-connection
#   migration to get wrong. FirstBrokerLoginFlowTest re-measures that fact on every gate run,
#   because the entire design rests on it.
#
#   The realms' own fixture providers (google, github, customer-acme, customer-acme-saml) name
#   `first broker login` explicitly in the committed exports, so they are unaffected by the rebinding
#   and keep the built-in flow.
#
# Usage:  KC_BASE_URL=https://<host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
#           backend/keycloak/configure-first-broker-login.sh [realm]
#         realm defaults to `axonia`.
#
# KC_BASE_URL is REQUIRED and deliberately has no default, for the same reason configure-web-client.sh
# gives: a localhost default would let somebody with the compose stack up pass the reachability
# preflight, reconfigure their dev realm and read a green success log while the realm they meant to
# fix stayed on the built-in flow. A missing variable is a loud, cheap failure; a silently wrong
# target is a quiet, expensive one.
#
# Requirements: curl + python3 on PATH, admin credentials for the target Keycloak, and the axonia
# extension jar loaded on that server. The jar is the one prerequisite this script cannot install:
# see the preflight below, which refuses to touch the realm without it.
#
# Safe to re-run, and production re-runs it: the flow copy tolerates the 409 it gets the second time,
# the execution is only added when it is not already there, and every other write is an idempotent
# full replace of named fields. FirstBrokerLoginFlowTest pins that property by running the script
# twice and comparing the executions.
#
# RECREATE_FLOW=1 is the ONE thing an ordinary re-run cannot do, and the reason it exists:
#
#   `axonia first broker login` is a SNAPSHOT of whatever Keycloak's built-in flow looked like on the
#   day it was first copied, and it does not track upstream afterwards. A plain re-run cannot refresh
#   it - step 1 gets a 409 and deliberately leaves the existing copy alone, which is precisely what
#   makes a re-run safe and precisely what makes it useless for this. So after a Keycloak upgrade
#   that changes the built-in first-broker-login flow, a re-run would report green against the stale
#   snapshot forever. Run it once with RECREATE_FLOW=1 instead and the copy is discarded and retaken:
#
#     RECREATE_FLOW=1 KC_BASE_URL=... KC_ADMIN_USER=... KC_ADMIN_PASS=... \
#       backend/keycloak/configure-first-broker-login.sh axonia
#
#   Off by default, and NOT wanted on an ordinary re-run. Recreating is destructive in a way
#   re-running is not: any hand-made change to the flow goes with it, and between the unbind and the
#   rebind the realm is briefly back on Keycloak's built-in flow, so a first broker login landing in
#   that window is offered neither link.
#
# If the target Keycloak sits behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID
# and CF_ACCESS_CLIENT_SECRET to a service token that application accepts.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"

# Keycloak's built-in flow, and the name of our copy. The copy's name is also what the realm is bound
# to and what FirstBrokerLoginFlowTest asserts, so it is a constant in three places and must agree.
BUILTIN_FLOW="first broker login"
FLOW="axonia first broker login"

# The provider ids SiblingLinkAuthenticatorFactory and SuccessionLinkAuthenticatorFactory register
# under, IN THE ORDER THEY MUST RUN inside the subflow. The list is the specification of the order:
# everything below installs whatever is in it, and the read-backs assert this exact sequence.
#
# Sibling linking first: it keys on the upstream subject and never reads an address, so where it can
# answer it is the stronger answer. Succession second: it keys on an address, under a window a
# customer opened, and only for somebody already federated on the predecessor connection.
# ${FALLBACK_AUTHENTICATOR} last, because it creates a brand new local user for any arrival it does
# not recognise, and after that there is no returning member left to link.
AUTHENTICATORS=("axonia-sibling-link" "axonia-succession-link")

# The built-in subflow our authenticators go into, by the name it has BEFORE the copy. Keycloak
# renames every subflow when it copies a flow: the copy's subflow is called
# "axonia first broker login User creation or linking", the new flow's name prefixed onto the old
# alias. Measured on 26.7.3. Nothing here hardcodes that composed name - it is discovered below,
# because the prefixing rule is undocumented and could change - but the suffix is what identifies it.
SUBFLOW_SUFFIX="User creation or linking"

# The step every authenticator above must sit in FRONT of. Read back at the end: authenticators that
# ran first but no longer had the built-in create-user step behind them would break every genuinely
# new member instead of linking a returning one.
FALLBACK_AUTHENTICATOR="idp-create-user-if-unique"

# Every call to Keycloak is bounded. Unbounded is not a theoretical problem here: this script runs
# inside the backend gate, from SharedKeycloak's static initializer, so a wedged Keycloak that
# accepts a connection and then says nothing would hang the CI job until the runner's own limit
# killed it - a twenty-minute red with no message, instead of a thirty-second one that names the
# server. Generous rather than tight, because the admin API on a cold production Keycloak is slow
# before it is broken.
KC_TIMEOUT="${KC_TIMEOUT:-30}"
KC_CONNECT_TIMEOUT="${KC_CONNECT_TIMEOUT:-10}"

note() { printf '\033[36m> %s\033[0m\n' "$*"; }
ok()   { printf '\033[32m+ %s\033[0m\n' "$*"; }

# 1 only between the RECREATE_FLOW unbind and the rebind in step 6. While it is 1 the realm is
# running Keycloak's BUILT-IN first-broker-login flow, which is pre-0074 behaviour: a member arriving
# on a second alias of their connection, or on the connection that succeeded theirs, is offered no
# link at all and is created as a second person. Every failure in that window leaves it that way, not
# only the DELETE that first named it, and an operator who is not told walks away from a red run
# believing the realm is untouched.
REALM_UNBOUND=0

# The shared "and the realm is still unbound" failure. Routed through die() rather than substituted
# at the twenty-odd call sites in that window, so a failure path added later cannot forget it.
die_unbound() {
  printf '\033[31mx %s\n\n  THE REALM IS ON '\''%s'\'' UNTIL THIS SCRIPT COMPLETES. RECREATE_FLOW unbound it and this run never got as far as rebinding, so first broker login is pre-0074 until you finish. Fix the cause above, then re-run WITH RECREATE_FLOW=1 AGAIN: a plain re-run may find '\''%s'\'' already exists, take the 409 branch in step 1 and leave a stale copy in place, silently abandoning the recreation you asked for instead of finishing it.\033[0m\n' \
    "$*" "${BUILTIN_FLOW}" "${FLOW}" >&2
  exit 1
}

die() {
  if [ "${REALM_UNBOUND}" = "1" ]; then
    die_unbound "$*"
  fi
  printf '\033[31mx %s\033[0m\n' "$*" >&2
  exit 1
}

access_header_file() {
  if [ -n "${CF_ACCESS_CLIENT_ID:-}" ] && [ -n "${CF_ACCESS_CLIENT_SECRET:-}" ]; then
    printf 'header = "CF-Access-Client-Id: %s"\nheader = "CF-Access-Client-Secret: %s"\n' \
      "${CF_ACCESS_CLIENT_ID}" "${CF_ACCESS_CLIENT_SECRET}"
  fi
}

[ -n "${KC_BASE_URL:-}" ] \
  || die "KC_BASE_URL is unset or empty. Set it to the Keycloak you actually mean to reconfigure, for example KC_BASE_URL=https://<keycloak-host> for production or KC_BASE_URL=http://localhost:8081 for the local compose stack. There is no default on purpose: this script installs an authentication flow on deployed realms, and a wrong-but-reachable target would report success while the realm you meant to fix stayed on the built-in flow."

curl -fsS -o /dev/null --max-time 5 --config <(access_header_file) \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Set KC_BASE_URL to the target deployment."

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" 2>/dev/null; }
urlenc() { python3 -c 'import sys,urllib.parse; print(urllib.parse.quote(sys.argv[1], safe=""))' "$1"; }

# A JSON string literal, correctly escaped. Realm and flow names are operator input and one of them
# contains spaces already; hand-quoting them into a payload is how a name with a quote or a backslash
# in it becomes a malformed request nobody can read.
json_string() { python3 -c 'import json,sys; print(json.dumps(sys.argv[1]))' "$1"; }

# Every curl below carries these. Kept as one array so a call site cannot quietly be the one that
# forgot them.
CURL_LIMITS=(--max-time "${KC_TIMEOUT}" --connect-timeout "${KC_CONNECT_TIMEOUT}")

# Secrets travel on stdin or through the environment, never through process arguments: anything in a
# command's argv is readable with `ps -o args=` by any process on the host while it runs.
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
  || die "Could not obtain an admin token from ${KC_BASE_URL} as ${KC_ADMIN_USER}. Check KC_ADMIN_USER / KC_ADMIN_PASS and that the admin-cli client is enabled on the ${KC_ADMIN_REALM} realm. If this Keycloak sits behind a Cloudflare Access application, its redirect to a login page arrives here as an empty token rather than as an error: set CF_ACCESS_CLIENT_ID and CF_ACCESS_CLIENT_SECRET to a service token that application accepts."
ok "Got admin token"

auth_header_file() { printf 'header = "Authorization: Bearer %s"\n' "${ADMIN_TOKEN}"; access_header_file; }

kc_get() { curl -fsS "${CURL_LIMITS[@]}" "${API}$1" --config <(auth_header_file); }

# The exact words the operator needs when the jar is not there. Kept in one place because the
# preflight below and the execution write further down are the same failure seen from two distances,
# and two drifting copies of an instruction is how an operator ends up chasing the wrong thing.
#
# Takes the missing provider id as an argument rather than reading a global: both call sites are
# inside a loop over ${AUTHENTICATORS[@]} now, and a hint that names one authenticator while the
# server is missing the other one sends the operator looking at the wrong half of the same jar.
jar_hint() {
  printf '%s' "The usual cause is that the axonia provider jar is not loaded: it must be at /opt/keycloak/providers/axonia-keycloak-linking.jar and the image must have been rebuilt (kc.sh build) since it was added. Check GET ${API}/authentication/authenticator-providers for '$1' before anything else."
}

# ---------------------------------------------------------------------------------------------
# 0. The one prerequisite this script cannot install.
# ---------------------------------------------------------------------------------------------
# Checked BEFORE anything is written, and for EVERY authenticator rather than for the first one it
# will need. Keycloak refuses an execution naming an authenticator it does not know, and finding that
# out at step 3 leaves a half-built flow behind on a realm that was working - which is exactly what a
# per-authenticator preflight inside the install loop would reintroduce, one pass later. Here it
# costs one GET and changes nothing.
note "Checking that ${AUTHENTICATORS[*]} are registered on this server"
# Read and test in two steps, so a realm that does not exist is not reported as a missing jar. Both
# arrive here as a non-zero exit, and sending an operator to rebuild an image over a typo in a realm
# name is a long way to walk for nothing.
PROVIDERS="$(kc_get "/authentication/authenticator-providers")" \
  || die "Could not list the authenticator providers of realm '${KC_REALM}' at ${KC_BASE_URL}. Check that the realm exists, and that ${KC_ADMIN_USER} has manage-realm on it - roadmap 0072 removed that role from the backend's service account on purpose, so this needs real admin credentials. Nothing was changed."
for AUTHENTICATOR in "${AUTHENTICATORS[@]}"; do
  printf '%s' "${PROVIDERS}" \
    | AUTHENTICATOR="${AUTHENTICATOR}" python3 -c 'import sys,json,os; sys.exit(0 if os.environ["AUTHENTICATOR"] in {p["id"] for p in json.load(sys.stdin)} else 1)' \
    || die "This Keycloak does not know the '${AUTHENTICATOR}' authenticator, so the flow cannot be built and nothing has been changed. $(jar_hint "${AUTHENTICATOR}")"
  ok "'${AUTHENTICATOR}' is registered"
done

# ---------------------------------------------------------------------------------------------
# 0b. Optional: throw the existing copy away so step 1 takes a fresh one.
# ---------------------------------------------------------------------------------------------
# This is the only way to refresh a stale copy after a Keycloak upgrade has changed the built-in
# flow. An ordinary re-run cannot: step 1 gets a 409 and leaves whatever is there in place, and the
# read-back at the end only inspects the one subflow, so it never notices that the other eleven
# executions are a version behind. See the RECREATE_FLOW paragraph in the header.
#
# The ORDER here is load-bearing, and it was measured on 26.7.3 rather than assumed. DELETE on a flow
# the realm is bound to answers a bare HTTP 500 with {"error":"unknown_error"} - nothing whatsoever
# about the cause - and the flow is still there afterwards. The reason appears only in the server
# log, as "ModelException: Cannot remove authentication flow, it is currently in use". So the realm
# goes back on the built-in flow FIRST, and only then is the copy deleted.
# Checked against the literal "1", not `-n`: an operator reaching for the common VAR=0-means-off
# convention would otherwise find RECREATE_FLOW=0 is non-empty and triggers the destructive path
# they meant to leave off. Only the documented opt-in value activates it.
if [ "${RECREATE_FLOW:-0}" = "1" ]; then
  note "RECREATE_FLOW is set: discarding the existing '${FLOW}' so a fresh copy is taken"
  FLOWS="$(kc_get "/authentication/flows")" \
    || die "Could not list the authentication flows of realm '${KC_REALM}'. Nothing was changed."
  EXISTING_FLOW_ID="$(FLOWS="${FLOWS}" WANTED="${FLOW}" python3 -c \
    'import json,os,sys; print(next((f["id"] for f in json.loads(os.environ["FLOWS"]) if f.get("alias") == os.environ["WANTED"]), ""))')" \
    || die "Could not look for '${FLOW}' among the flows of realm '${KC_REALM}'. Nothing was changed."

  if [ -z "${EXISTING_FLOW_ID}" ]; then
    ok "There is no '${FLOW}' to discard, so this is a first install and RECREATE_FLOW changes nothing"
  else
    note "Putting realm '${KC_REALM}' back on '${BUILTIN_FLOW}' so the copy stops being in use"
    printf '{"realm":%s,"firstBrokerLoginFlow":%s}' \
      "$(json_string "${KC_REALM}")" "$(json_string "${BUILTIN_FLOW}")" \
      | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT "${API}" \
          --config <(auth_header_file) \
          -H 'Content-Type: application/json' --data-binary @- \
      || die "Could not put realm '${KC_REALM}' back on '${BUILTIN_FLOW}'. Nothing was deleted, so the realm is exactly as it was."
    REALM_UNBOUND=1

    note "Deleting '${FLOW}' (${EXISTING_FLOW_ID})"
    curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X DELETE "${API}/authentication/flows/${EXISTING_FLOW_ID}" \
        --config <(auth_header_file) \
      || die "Keycloak refused to delete '${FLOW}'. The realm was just put back on '${BUILTIN_FLOW}', so whatever still holds the flow names it directly - most likely an identity provider whose firstBrokerLoginFlowAlias is '${FLOW}'. Keycloak reports this as a bare HTTP 500; the reason is only in the server log, as \"Cannot remove authentication flow, it is currently in use\". Check GET ${API}/identity-provider/instances, clear the blocker, and note that the copy is still sitting there: this DELETE is what was supposed to remove it."
    ok "Discarded the old '${FLOW}'"
  fi
fi

# ---------------------------------------------------------------------------------------------
# 1. The flow itself, copied from the built-in.
# ---------------------------------------------------------------------------------------------
# Copied rather than authored: the built-in flow is a dozen executions across six levels, it changes
# between Keycloak versions, and every one of them is behaviour axonia wants to keep. Copying takes
# whatever the running server's version of that flow is and adds one step to it; authoring would
# freeze one version's idea of first-broker-login into this file and silently stop tracking upstream.
#
# A 409 on re-run is the normal second-run outcome and not an error - production re-runs this script.
# `--fail` is deliberately NOT used here, because it would collapse "already exists" and "the realm
# does not exist" into the same non-zero exit.
note "Copying '${BUILTIN_FLOW}' to '${FLOW}' in realm '${KC_REALM}'"
COPY_STATUS="$(printf '{"newName":%s}' "$(json_string "${FLOW}")" \
  | curl -sS "${CURL_LIMITS[@]}" -o /dev/null -w '%{http_code}' -X POST "${API}/authentication/flows/$(urlenc "${BUILTIN_FLOW}")/copy" \
      --config <(auth_header_file) \
      -H 'Content-Type: application/json' --data-binary @-)" \
  || die "Could not reach ${KC_BASE_URL} to copy '${BUILTIN_FLOW}'. curl itself failed, so this is a connection, TLS or timeout problem rather than anything Keycloak decided."
case "${COPY_STATUS}" in
  201) ok "Created '${FLOW}'" ;;
  409) ok "'${FLOW}' already exists, leaving it in place" ;;
  *) die "Copying '${BUILTIN_FLOW}' returned HTTP ${COPY_STATUS}. Check that realm '${KC_REALM}' exists at ${KC_BASE_URL} and that ${KC_ADMIN_USER} has manage-realm on it - roadmap 0072 removed that role from the backend's service account on purpose, so this needs real admin credentials." ;;
esac

# ---------------------------------------------------------------------------------------------
# 2. Find the copied subflow, by its id rather than by a name we guessed.
# ---------------------------------------------------------------------------------------------
# The executions listing is FLAT: one entry per execution across every nesting level, each carrying
# `level` and `index` relative to its parent, and subflow entries carrying `authenticationFlow: true`
# plus a `flowId`. The subflow's own alias is not in this listing at all - `displayName` holds it for
# a subflow, but that is the renamed one, so the alias is read from the flow representation itself.
note "Locating the '${SUBFLOW_SUFFIX}' subflow of '${FLOW}'"
FLOW_EXECUTIONS="$(kc_get "/authentication/flows/$(urlenc "${FLOW}")/executions")" \
  || die "Could not list the executions of '${FLOW}' in realm '${KC_REALM}'."

# The listing arrives through the environment rather than through a pipe, because `python3 - <<PY`
# takes its PROGRAM from stdin: a pipe into it is read as source and the data never reaches
# json.load. Every heredoc'd python in this script and in configure-web-client.sh is fed the same
# way for that reason.
SUBFLOW_FLOW_ID="$(FLOW_EXECUTIONS="${FLOW_EXECUTIONS}" SUFFIX="${SUBFLOW_SUFFIX}" python3 - <<'PY'
import json, os, sys

suffix = os.environ["SUFFIX"]
# Keycloak prefixes the new flow's name onto every copied subflow's alias, so match on the suffix
# rather than on equality. Equality would work only on an uncopied flow, which is not this one.
matches = [e for e in json.loads(os.environ["FLOW_EXECUTIONS"])
           if e.get("authenticationFlow") and (e.get("displayName") or "").endswith(suffix)]
if len(matches) != 1:
    print("expected exactly one subflow whose name ends with %r, found %d" % (suffix, len(matches)),
          file=sys.stderr)
    sys.exit(1)
print(matches[0]["flowId"])
PY
)" || die "Could not find the '${SUBFLOW_SUFFIX}' subflow inside '${FLOW}'. That subflow is part of Keycloak's built-in first-broker-login flow, so either the copy is not what this script built, or this Keycloak's built-in flow has been restructured. Inspect GET ${API}/authentication/flows/$(urlenc "${FLOW}")/executions before changing anything else."

SUBFLOW_ALIAS="$(kc_get "/authentication/flows/${SUBFLOW_FLOW_ID}" | jget '["alias"]')" \
  || die "Could not read the subflow ${SUBFLOW_FLOW_ID} back from '${FLOW}'."
SUBFLOW_PATH="/authentication/flows/$(urlenc "${SUBFLOW_ALIAS}")/executions"
ok "Subflow is '${SUBFLOW_ALIAS}'"

# Only the subflow's DIRECT children. Asked for through the subflow's own alias rather than filtered
# out of the parent flow's listing, because `level` and `index` are relative to a parent and the flat
# parent listing contains several unrelated executions that also read as level 1, index 0.
direct_children() {
  kc_get "${SUBFLOW_PATH}" \
    | python3 -c 'import sys,json; json.dump([e for e in json.load(sys.stdin) if e.get("level") == 0], sys.stdout)'
}

ours() {
  direct_children \
    | PROVIDER="${AUTHENTICATOR}" python3 -c 'import sys,json,os; print(json.dumps([e for e in json.load(sys.stdin) if e.get("providerId") == os.environ["PROVIDER"]]))'
}

# The subflow's direct children as one space-separated line of provider ids, in index order. Sorted
# rather than read off the listing's arrival order, because the index is the thing being asserted. A
# subflow child carries no `providerId` at all, so it reads as "(subflow)" and can never be mistaken
# for an authenticator.
subflow_order() {
  direct_children \
    | python3 -c 'import sys,json; print(" ".join(e.get("providerId") or "(subflow)" for e in sorted(json.load(sys.stdin), key=lambda e: e.get("index", 0))))'
}

# The one sequence everything below is trying to produce, and the thing the read-backs compare
# against. ${AUTHENTICATORS[*]} joins on the first character of IFS, which this script never assigns,
# so it is a space.
EXPECTED_PREFIX="${AUTHENTICATORS[*]} ${FALLBACK_AUTHENTICATOR}"

# ---------------------------------------------------------------------------------------------
# 2b. Is the order already right?
# ---------------------------------------------------------------------------------------------
# Read BEFORE anything is installed, and the answer is used only to skip the raising below. It is
# what keeps a steady-state re-run at zero writes: without it the reverse walk issues its raise calls
# unconditionally, and while those two calls are in flight the subflow really does hold succession
# linking ahead of sibling linking. Production re-runs this script, so that window would be opened on
# a live realm every time, for a flow that was already correct.
#
# This read must NOT die on an order it does not like - on a first install there is no order to like
# yet, and on a scrambled flow the wrong order is precisely what the rest of the script is here to
# repair. Only the read itself failing is an error.
note "Reading the current order of '${SUBFLOW_ALIAS}'"
ORDER_BEFORE="$(subflow_order)" \
  || die "Could not read the executions of '${SUBFLOW_ALIAS}'. Nothing has been changed."
case "${ORDER_BEFORE} " in
  "${EXPECTED_PREFIX} "*)
    ORDER_ALREADY_RIGHT=1
    ok "Order is already '${EXPECTED_PREFIX}', so nothing needs moving"
    ;;
  *)
    ORDER_ALREADY_RIGHT=0
    note "Order is '${ORDER_BEFORE}', so every authenticator will be moved to the front"
    ;;
esac

# ---------------------------------------------------------------------------------------------
# 3 to 5. Each authenticator: the execution, its requirement, and its position.
# ---------------------------------------------------------------------------------------------
# WALKED BACKWARDS, and that is not a bug. Step 5 below moves whichever authenticator this pass is
# handling all the way to index 0, so the LAST one moved is the one that ends up first. Walking
# ${AUTHENTICATORS[@]} in reverse is what turns that single "raise this one to the front" move into
# the declared order, with no second positioning algorithm that would have to reason about where the
# others already sit. Walk it forwards and the subflow ends up holding the list back to front.
#
# It repairs as well as installs, which is why the raising is unconditional whenever the order is not
# already right: a flow somebody reordered by hand, or one an interrupted run left half-built, comes
# back to the declared order without anybody having to work out which execution to move where.
for (( idx=${#AUTHENTICATORS[@]}-1 ; idx>=0 ; idx-- )); do
  AUTHENTICATOR="${AUTHENTICATORS[idx]}"

  # -------------------------------------------------------------------------------------------
  # 3. The execution.
  # -------------------------------------------------------------------------------------------
  # Added only when it is not already there. A second POST would add a SECOND copy of the same
  # authenticator rather than being ignored, and two of them in one subflow is a flow nobody wrote
  # and nobody can reason about - so the guard is what makes re-running this script safe, not a
  # nicety.
  EXISTING_COUNT="$(ours | python3 -c 'import sys,json; print(len(json.load(sys.stdin)))')" \
    || die "Could not read the executions of '${SUBFLOW_ALIAS}' back. Nothing has been added."
  if [ "${EXISTING_COUNT}" = "0" ]; then
    note "Adding '${AUTHENTICATOR}' to '${SUBFLOW_ALIAS}'"
    printf '{"provider":"%s"}' "${AUTHENTICATOR}" \
      | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X POST "${API}/authentication/flows/$(urlenc "${SUBFLOW_ALIAS}")/executions/execution" \
          --config <(auth_header_file) \
          -H 'Content-Type: application/json' --data-binary @- \
      || die "Keycloak refused to add the '${AUTHENTICATOR}' execution to '${SUBFLOW_ALIAS}'. $(jar_hint "${AUTHENTICATOR}")"
    ok "Added '${AUTHENTICATOR}'"
  elif [ "${EXISTING_COUNT}" = "1" ]; then
    ok "'${AUTHENTICATOR}' is already an execution of '${SUBFLOW_ALIAS}'"
  else
    die "'${SUBFLOW_ALIAS}' holds ${EXISTING_COUNT} copies of '${AUTHENTICATOR}'. An earlier run added a duplicate. Delete all but one in the admin console, under Authentication -> ${FLOW}, then re-run this script."
  fi

  # -------------------------------------------------------------------------------------------
  # 4. Requirement.
  # -------------------------------------------------------------------------------------------
  # A newly created execution defaults to DISABLED - measured on 26.7.3, `requirement: "DISABLED"`,
  # priority one above the last sibling - so the authenticator would sit in the flow doing nothing
  # at all, which is exactly the failure a green script run must not be able to hide.
  #
  # ALTERNATIVE and not REQUIRED. The subflow's semantics are "one of these alternatives succeeds":
  # under REQUIRED, an arrival this authenticator has nothing to link would fail the whole subflow
  # instead of falling through to the next alternative and finally to ${FALLBACK_AUTHENTICATOR},
  # which is every genuinely new member. With two of them, REQUIRED on either would also mean an
  # arrival the OTHER one recognises still fails, which is most of them.
  #
  # The FULL representation is PUT back with only `requirement` changed. Sending a partial one drops
  # `priority`, which Keycloak then reads as 0 and silently reorders the execution to the front - the
  # right answer here by accident, and an invisible reordering of somebody else's flow in general.
  note "Setting '${AUTHENTICATOR}' to ALTERNATIVE"
  ours | jget '[0]' > /dev/null || die "Could not read the '${AUTHENTICATOR}' execution back."
  ours \
    | python3 -c 'import sys,json; e = json.load(sys.stdin)[0]; e["requirement"] = "ALTERNATIVE"; print(json.dumps(e))' \
    | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT "${API}/authentication/flows/$(urlenc "${SUBFLOW_ALIAS}")/executions" \
        --config <(auth_header_file) \
        -H 'Content-Type: application/json' --data-binary @- \
    || die "Could not set '${AUTHENTICATOR}' to ALTERNATIVE in '${SUBFLOW_ALIAS}'."

  # -------------------------------------------------------------------------------------------
  # 5. Position.
  # -------------------------------------------------------------------------------------------
  # Skipped entirely when 2b found the order already right, and that is the whole of a steady-state
  # re-run: the two passes below would otherwise raise unconditionally, and between them the subflow
  # holds succession linking ahead of sibling linking. Safe to skip because an order starting with
  # ${EXPECTED_PREFIX} means both authenticators are already present, so neither pass above can have
  # added one that is now sitting unraised at the end - and if that reasoning is ever wrong, 5b below
  # re-reads the order and refuses to bind the realm.
  #
  # Otherwise: to the front, unconditionally, because the reverse walk is what makes "each one to the
  # front" come out as the declared order. What every pass leaves behind it is
  # ${FALLBACK_AUTHENTICATOR}, and that is the point: it creates a brand new local user for any
  # arrival it does not recognise, so once it has run there is no returning member left to link.
  #
  # raise-priority swaps this execution with the one above it, one place per call, and answers 204
  # whether or not it moved - so the loop reads the index back rather than counting calls. From a
  # freshly added execution that is one call per sibling ahead of it, which in the built-in subflow
  # is two on the first pass and three on the second; the bound is generous and only guards against a
  # shape where the index never reaches 0, which would otherwise spin forever.
  #
  # Every read below carries its own `|| die`. `jget` silences python's stderr, so an empty or
  # unexpected response here would otherwise make the command substitution fail and `set -e` end the
  # run with no output at all - halfway through a sequence of writes, which is the one place in this
  # script where a silent exit would be genuinely expensive.
  if [ "${ORDER_ALREADY_RIGHT}" = "1" ]; then
    ok "'${AUTHENTICATOR}' is already in position"
    continue
  fi

  EXECUTION_ID="$(ours | jget '[0]["id"]')" \
    || die "Could not read the id of the '${AUTHENTICATOR}' execution in '${SUBFLOW_ALIAS}'. It was just written, so this is a read failing rather than a write that did not land; re-run."
  RAISED=0
  for _ in $(seq 1 20); do
    INDEX="$(ours | jget '[0]["index"]')" \
      || die "Could not read the position of '${AUTHENTICATOR}' in '${SUBFLOW_ALIAS}' while moving it to the front. It may be part way there: re-run, which is safe."
    if [ "${INDEX}" = "0" ]; then
      RAISED=1
      break
    fi
    note "Raising '${AUTHENTICATOR}' from index ${INDEX}"
    curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X POST "${API}/authentication/executions/${EXECUTION_ID}/raise-priority" \
        --config <(auth_header_file) -H 'Content-Type: application/json' \
      || die "Could not raise the priority of '${AUTHENTICATOR}' in '${SUBFLOW_ALIAS}'."
  done
  # The bound above running out is a write that never landed, and it is worth its own words: the
  # whole-order check below would report the resulting order without saying that this is why.
  [ "${RAISED}" = "1" ] \
    || die "'${AUTHENTICATOR}' would not move to the front of '${SUBFLOW_ALIAS}'. It is still at index ${INDEX} after 20 raise-priority calls, which means something ahead of it will not give the position up."
done

# ---------------------------------------------------------------------------------------------
# 5b. The order, read back as one sequence.
# ---------------------------------------------------------------------------------------------
# The order IS the behaviour, so it is read back whole rather than one authenticator at a time. A
# per-authenticator "am I at index 0" check passes happily on a subflow where both landed at the
# front the wrong way round, and that is precisely the failure worth catching: succession linking
# ahead of sibling linking answers on an ADDRESS where a check on the upstream SUBJECT would have
# answered, and either of them behind ${FALLBACK_AUTHENTICATOR} never runs at all.
#
# Note that a prefix comparison asserts ADJACENCY, not merely precedence: ${FALLBACK_AUTHENTICATOR}
# must sit IMMEDIATELY behind the pair. That is deliberate - it is the shape Keycloak's built-in
# subflow has, and a step this script did not put between them is a change to first broker login that
# nobody here reasoned about. It also means a future Keycloak that inserts one of its own would fail
# every run of this script, with a message naming an order rather than the upgrade that caused it.
note "Checking the order of '${SUBFLOW_ALIAS}'"
FINAL_ORDER="$(subflow_order)" \
  || die "Could not read '${SUBFLOW_ALIAS}' back to check the order of its executions."
case "${FINAL_ORDER} " in
  "${EXPECTED_PREFIX} "*) ok "'${SUBFLOW_ALIAS}' starts with '${EXPECTED_PREFIX}'" ;;
  *) die "'${SUBFLOW_ALIAS}' runs its executions in the order '${FINAL_ORDER}', and it must start with '${EXPECTED_PREFIX}'. Any other order means an arrival is created as a new user before a link is attempted, or is linked on a weaker piece of evidence than the one that would have answered." ;;
esac

# ---------------------------------------------------------------------------------------------
# 6. Bind it at the realm.
# ---------------------------------------------------------------------------------------------
# PUT only this one field. `RepresentationToModel.updateRealm` applies non-null fields only, so a
# partial representation leaves every setting it omits untouched - the same property
# configure-web-client.sh relies on. A read-modify-write round trip would materialize defaults the
# realm never had, which is silent drift against the committed export.
note "Binding realm '${KC_REALM}' to '${FLOW}'"
printf '{"realm":%s,"firstBrokerLoginFlow":%s}' \
  "$(json_string "${KC_REALM}")" "$(json_string "${FLOW}")" \
  | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT "${API}" \
      --config <(auth_header_file) \
      -H 'Content-Type: application/json' --data-binary @- \
  || die "Could not bind realm '${KC_REALM}' to '${FLOW}'. The flow itself is built and correct; only the realm binding is missing, so nothing is using it yet. Check that ${KC_ADMIN_USER} has manage-realm and re-run."
REALM_UNBOUND=0

# ---------------------------------------------------------------------------------------------
# 7. Read it all back.
# ---------------------------------------------------------------------------------------------
# A silent no-op is the failure mode this whole script exists to prevent, so a 204 is not taken as
# proof of anything. Every claim the header above makes is re-derived here from what the server
# actually returns.
note "Reading the realm and the flow back"
REALM_JSON="$(kc_get "")" || die "Could not read realm '${KC_REALM}' back."
CHILDREN_JSON="$(direct_children)" || die "Could not read '${SUBFLOW_ALIAS}' back."

REALM_JSON="${REALM_JSON}" CHILDREN_JSON="${CHILDREN_JSON}" FLOW="${FLOW}" \
  AXONIA_AUTHENTICATORS="${AUTHENTICATORS[*]}" FALLBACK="${FALLBACK_AUTHENTICATOR}" python3 - <<'PY' \
  || die "Realm '${KC_REALM}' did not come back carrying the flow that was just built."
import json, os, sys

realm = json.loads(os.environ["REALM_JSON"])
# Sorted rather than trusted to arrive ordered: index is the thing being asserted, so reading the
# sequence off the listing's own order would be assuming the answer.
children = sorted(json.loads(os.environ["CHILDREN_JSON"]), key=lambda e: e.get("index", 0))
flow = os.environ["FLOW"]
# Space separated because that is what ${AUTHENTICATORS[*]} produces and a provider id has no spaces.
# Named apart from the array it is built from: a command-prefix assignment over an array's own name is
# safe in bash, but it is a line every reader has to prove safe again.
authenticators = os.environ["AXONIA_AUTHENTICATORS"].split()
fallback = os.environ["FALLBACK"]
problems = []

if realm.get("firstBrokerLoginFlow") != flow:
    problems.append("the realm's firstBrokerLoginFlow is %r, expected %r - no connection is running the new flow"
                    % (realm.get("firstBrokerLoginFlow"), flow))

for authenticator in authenticators:
    ours = [e for e in children if e.get("providerId") == authenticator]
    if len(ours) != 1:
        problems.append("the subflow holds %d executions of %r, expected exactly 1" % (len(ours), authenticator))
    elif ours[0].get("requirement") != "ALTERNATIVE":
        problems.append("%s is %r, expected ALTERNATIVE - it is in the flow but will not run"
                        % (authenticator, ours[0].get("requirement")))

# Held to "exactly one" for the same reason each authenticator is, rather than checked for presence
# and then indexed at [0]. Two create-user steps in one subflow is a shape nobody designed, and
# reading only the first of them would report a healthy order while the second sat in front.
followers = [e for e in children if e.get("providerId") == fallback]
if len(followers) != 1:
    problems.append("the subflow holds %d executions of %r, expected exactly 1 - with none, an arrival that no "
                    "linking authenticator recognises gets no account created at all"
                    % (len(followers), fallback))

# The whole leading sequence in ONE comparison, rather than each execution against its own idea of
# where it belongs. Every per-execution check above is satisfied by a subflow whose first two steps
# are the right two in the wrong order, and the order is the entire behaviour.
#
# This replaced a check that the fallback merely FOLLOWS the authenticators, so it now asserts
# adjacency: the fallback must sit IMMEDIATELY behind the pair, with nothing in between. That is the
# shape Keycloak 26.7.3 ships (create-user at priority 10, "Handle Existing Account" at 20), and a
# step this script did not put between them is a change to first broker login nobody here reasoned
# about. The cost is that a future Keycloak inserting one of its own would fail every run with a
# message naming an order rather than the upgrade behind it.
expected = authenticators + [fallback]
leading = [e.get("providerId") for e in children[:len(expected)]]
if leading != expected:
    problems.append("the subflow leads with %s, expected %s - in any other order an arrival is created as a new "
                    "user before a link is attempted, or is linked on weaker evidence than the step ahead of it "
                    "would have used" % (leading, expected))

if problems:
    print("\n".join("  " + p for p in problems), file=sys.stderr)
    sys.exit(1)

for e in children:
    print("  %d. %-12s %s" % (e["index"], e["requirement"], e.get("providerId") or e.get("displayName")))
PY

cat <<EOF

$(ok "Done.")

  Realm '${KC_REALM}' now runs '${FLOW}' for first broker login, and every identity provider that
  does not name a flow of its own inherits it - which is every connection the backend provisions.

  Providers that DO name a flow explicitly keep theirs. The committed fixture providers name
  '${BUILTIN_FLOW}', so they are deliberately untouched by this.

  '${FLOW}' is a SNAPSHOT of '${BUILTIN_FLOW}' as it was when it was first copied, and it does not
  track upstream. After a Keycloak upgrade that changes the built-in flow, a plain re-run will NOT
  refresh it - it finds the copy already there and leaves it alone, reporting green against the old
  one. Retaking the copy is a separate, deliberate act:

      RECREATE_FLOW=1 KC_BASE_URL=${KC_BASE_URL} KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \\
        backend/keycloak/configure-first-broker-login.sh ${KC_REALM}

  That discards this flow and builds a new one from the current built-in. It is destructive: any
  hand-made change to the flow goes with it, and the realm is briefly back on '${BUILTIN_FLOW}'
  in between. Do not use it on an ordinary re-run.
EOF

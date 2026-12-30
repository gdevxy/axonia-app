#!/usr/bin/env bash
#
# Backfill the `axonia.connection` marker onto every identity provider that predates it.
#
# Why this exists: `KeycloakIdentityBrokerAdapter.upsertConnection` (see CONNECTION_KEY there) now
# writes `axonia.connection` on every provider it touches, so `axonia-sibling-link` inside the
# Keycloak process (see configure-first-broker-login.sh for what that authenticator does) can tell
# which providers belong to the same connection and offer a returning member the link. But
# "upserted" is the operative word: a connection nobody has edited since the day it was created is
# never touched, so it never gains the marker. Without this script the fix works for every NEW
# connection and does exactly nothing for the customers who have been here longest - the identical
# shape of silent failure the whole 0074 item exists to end, one layer up. Roadmap item, not this
# script, decided that failing that way even once is unacceptable; this script is what makes it not
# happen.
#
# Why it is a ONE-SHOT REPAIR and not permanent, unlike configure-first-broker-login.sh: everything
# this script writes is also written by the ordinary upsert path the next time a human edits that
# connection in the product. A realm created from today's export needs it for nothing - every
# provider in it either already carries the marker or is a realm-level social broker that must never
# carry one. It exists only to close the gap for rows that predate the marker, and once every
# environment has taken it, deleting it is the right move: see the one-shot list in this directory's
# README.
#
# ---------------------------------------------------------------------------------------------
# The one place the alias convention is parsed, and why that is acceptable here
# ---------------------------------------------------------------------------------------------
# `CONNECTION_KEY` inside KeycloakIdentityBrokerAdapter is deliberately NOT derived from the alias at
# runtime: SsoAliases' derived-alias marker exists to prevent an alias collision, not to be parsed,
# and re-deriving it across the process boundary into the Keycloak extension jar would make a naming
# convention load-bearing for identity linking where neither build could see it drift. That reasoning
# does not disappear here - it is why this script exists at all instead of teaching the sibling-link
# authenticator to parse aliases itself - but it does not forbid a one-shot maintenance script from
# doing the parsing itself, for a materially different reason: this script reads aliases that ALREADY
# EXIST, at a single point in time, under a human's direct supervision, and it is thrown away once
# every environment has run it. A convention drift here is caught by a human rereading this file
# before its next (and hopefully only) run on a given realm; a convention drift inside the extension
# jar would be a silent authentication-linking bug shipped to production with no build able to see it.
# One-shot-read-only-and-supervised is a different risk profile than always-on-and-autonomous, and
# that difference is the entire justification.
#
# The rule itself, copied from SsoAliases' DERIVED_MARKER javadoc: a base alias can never contain a
# doubled hyphen, and every derived (per-domain) alias contains one at a known position, so the two
# namespaces are disjoint by construction. Once a provider is known to belong to a customer connection
# (see below), its connection is therefore the substring of its alias before the FIRST doubled hyphen,
# or the whole alias when there is none.
#
# ---------------------------------------------------------------------------------------------
# Deciding CUSTOMER CONNECTION vs REALM-LEVEL SOCIAL BROKER: organization membership first, alias
# shape only as a fallback
# ---------------------------------------------------------------------------------------------
# An earlier version of this script decided this by alias shape alone: no Organization-prefix hyphen
# meant `google` or `github`. That is a guess, and a guess is the wrong tool when this script runs
# against production and a wrongly-skipped provider means a long-standing customer silently does not
# get the fix - the exact failure class this whole roadmap item exists to end. Ground truth exists and
# costs nothing extra to use: `KeycloakOrganizations.linkIdentityProvider` unconditionally links every
# provider `upsertConnection` writes to its Organization, and a realm-level social broker is never
# linked to any Organization at all. Whether a provider is linked is therefore a direct answer to "is
# this a customer connection", not an inference from how its alias happens to be spelled.
#
# MEASURED against a live Keycloak 26.7.3 rather than assumed which call surfaces that answer: a
# linked provider's own representation - both in the bulk `GET .../identity-provider/instances` list
# and in the single-provider `GET .../identity-provider/instances/{alias}` this script already makes -
# carries an `organizationId` field holding the linking Organization's id. An unlinked provider has no
# such key at all (not null, absent), verified against `google` and a synthetic unlinked OIDC provider.
# Confirmed the reverse too: a synthetic OIDC provider POSTed to the realm and then linked via
# `POST .../organizations/{orgId}/identity-providers` came back from both the bulk list and the single
# GET carrying `organizationId` before this script ever touched it. Keycloak 26.8 replaced that field
# with an `organizationLinks` list (re-measured against a live 26.8.0): a linked provider carries a
# non-empty list, an unlinked one carries none, and the decision below reads that. So the ground truth this script
# needs is already sitting in the same response it fetches to check for the marker - no separate
# `GET .../organizations` walk is needed, and none is done.
#
# The decision per provider, in order:
#   1. Already carries the marker - skip, unconditionally. Re-deciding a provider upsertConnection (or
#      an earlier run of this script) already classified would be pointless at best.
#   2. Linked to an Organization (non-empty `organizationLinks`) - a customer connection, mark it. This is
#      now the PRIMARY signal, per the ruling on this script's review: ground truth beats a guess.
#   3. Not linked, but the alias carries an Organization-prefix hyphen - still a customer connection,
#      mark it. This is the fallback the alias-only version used throughout; kept because organization
#      linking could in principle predate a connection whose alias was already provisioned the modern
#      way, and the old heuristic's answer is the safer one to fall back to in that corner: silently
#      skipping a real customer connection is the expensive mistake, marking one that turns out to
#      already be right is not.
#
#      Say plainly what that fallback actually does, because branch 4's "would be actively wrong" is
#      easy to read as a promise it does not make: branch 3 marks ANY unlinked provider whose alias
#      contains a hyphen, whether or not it is a connection. On the local dev realm that is exactly
#      what happened - the fixtures `customer-acme` and `customer-acme-saml` are hand-authored realm
#      furniture, not connections, and both were marked. It is harmless there and harmless in general:
#      each such alias derives a connection value of its own, so no two of them become siblings, and a
#      provider with no sibling is a provider `axonia-sibling-link` can never link anybody across.
#      Branch 4's warning is about the realm-level SOCIAL brokers specifically, where MANY members
#      would share one marker; a stray hyphenated fixture shares its marker with nobody. Marking one
#      is untidy, not unsafe, and that is the trade this fallback was chosen on.
#   4. Neither linked nor hyphenated - a realm-level social broker (`google`, `github`), skip it.
#      Marking one would be actively wrong: `axonia-sibling-link` would then treat every member who
#      ever signed in with Google as one "connection" to be cross-linked against, which is not what the
#      marker means and not what upsertConnection ever writes for them (it never touches these
#      providers at all).
#
# Every provider this script marks or skips prints WHICH of these reasons applied, so an operator
# reading the run's output can audit the decision instead of trusting it.
#
# RESIDUAL UNCERTAINTY, named rather than hidden: a customer connection that is BOTH unlinked to any
# Organization AND carries a hyphen-free alias would still be misclassified as a social broker - branch
# 4 above. SsoAliases' own javadoc records that the Organization-id prefix "applies to new connections
# only", so a connection old enough to predate that prefixing could in principle have a bare,
# unprefixed, hyphen-free alias. Organization linking is materially harder to have skipped than alias
# prefixing was, though: `upsertConnection` links every provider it ever touches, on every upsert, so a
# genuinely live customer connection would need to have gone completely untouched since before BOTH the
# alias-prefixing change and organization linking existed to reach this script still unlinked and still
# hyphen-free. That is a narrower window than the alias-only version risked, not a closed one. Before
# running this against a realm whose full history is not known, list its providers and confirm by hand
# that every hyphen-free, unlinked alias really is one of the realm's own social brokers.
#
# SECOND RESIDUAL, a footnote rather than a defect to fix: an absurdly long routable email domain,
# roughly 170+ characters after slugging, makes `SsoAliases.forDomain` truncate the base alias down
# to the bare Organization id before appending `--<domain slug>`. The parsing rule above then derives
# `<orgId>` from that alias, while `upsertConnection` stores `<orgId>-<slug>` for the same connection
# - a wrong write, and one that then fails this script's own read-back at the end, after other
# providers' writes have already landed. No such domain exists in practice: the derived alias would
# have to be at the 200-character ceiling, and the longest registrable domain is nowhere near it.
# Recorded rather than handled. If a realm ever holds a derived alias exactly 200 characters long,
# check that one by hand before running.
#
# ---------------------------------------------------------------------------------------------
# The PUT hazard - measured, not assumed
# ---------------------------------------------------------------------------------------------
# Adding a config key to an EXISTING identity provider means reading it and PUTting the whole
# representation back, because the admin API has no PATCH for this resource. Keycloak's admin API
# masks secret-shaped config fields on read: GET on an OIDC provider's `clientSecret` never returns
# the real value, it returns the literal string `**********`. A naive read-modify-write therefore
# risks writing that literal mask over a customer's real client secret and breaking their SSO for
# every one of their members at once - the single most expensive mistake this script could make.
#
# This was MEASURED against a live local Keycloak 26.7.3 (`axonia-dev` realm, `customer-acme`
# provider) rather than assumed, because the two most-cited answers to "does Keycloak overwrite a
# masked secret on PUT" disagree with each other depending on version, and getting this wrong against
# production is not a mistake with a quick undo:
#
#   1. Drove a full first-broker-login through `customer-acme` end to end (the same technique
#      BrokerLoginIntegrationTest and the manual harness in this directory's README use) and
#      confirmed the back-channel token exchange between axonia-dev and the upstream realm succeeds -
#      this is the baseline proof that the currently stored secret is the real one and that this
#      technique actually detects a broken secret.
#   2. GET the provider, PUT the exact same representation back unchanged - `clientSecret` included,
#      still reading `**********` - and repeated the same login. It still succeeded. Keycloak did NOT
#      write the literal mask over the stored secret; it recognised the sentinel and left the real
#      value in place.
#   3. As a negative control, PUT the representation back with `clientSecret` set to a value that is
#      neither the mask nor the real secret. The same login then failed with a 502 at the exact
#      back-channel step, proving step 2's result was not a coincidence of Keycloak ignoring the field
#      entirely - a genuinely different value DOES get written and DOES break the connection.
#   4. Restored the real secret explicitly and confirmed the login succeeds again, leaving the local
#      realm exactly as this script found it.
#
# Conclusion: a PUT of the unmodified GET representation, masked secret and all, is safe on this
# Keycloak version - which is exactly what this script does. It never touches `clientSecret` or any
# other field; it reads a provider's current representation, adds one key to `config`, and PUTs that
# same object straight back. If a future Keycloak version ever changes this behaviour, the read-back
# verification at the end of this script (which checks the marker landed, not that logins still work)
# would NOT catch a corrupted secret - that risk is accepted here because it was measured on the
# version this repository actually runs, pinned by KeycloakVersionPinTest, and re-measuring this
# specific behaviour is worth doing again before ever running this script against a Keycloak minor
# newer than what was measured above.
#
# The four-step measurement above exercised only the OIDC provider's `clientSecret` - the one field
# this realm has that Keycloak masks on read. `customer-acme-saml`'s config was round-tripped by the
# same PUT-unchanged mechanism and its OWN read-back verification (the marker landing, every other
# field unchanged) was checked, but not independently proven safe by a login before and after the way
# the OIDC secret was. That gap is low risk rather than untested-and-ignored: SAML identity-provider
# config in this realm carries no secret-shaped field at all - no clientSecret, no masked credential of
# any kind, only URLs, booleans and signing-related settings that Keycloak's admin API never masks on
# read. There is nothing in a SAML provider's representation for the masking behaviour above to apply
# to, so the PUT-unchanged mechanism has nothing to get wrong there that the OIDC measurement did not
# already cover for every provider this script writes.
#
# Usage:  KC_BASE_URL=https://<host> KC_ADMIN_USER=<admin> KC_ADMIN_PASS=<password> \
#           backend/keycloak/backfill-connection-marker.sh [realm]
#         realm defaults to `axonia`.
#
# KC_BASE_URL is REQUIRED and deliberately has no default, for the same reason every other script in
# this directory gives: a localhost default would let somebody with the compose stack up pass the
# reachability preflight, backfill their dev realm and read a green success log while the realm they
# meant to fix stayed exactly as broken as before. A missing variable is a loud, cheap failure; a
# silently wrong target is a quiet, expensive one.
#
# Safe to re-run: a provider that already carries the marker is left untouched (see below), so a
# second run against an already-backfilled realm reports everything already marked and changes
# nothing. That is also how it was rehearsed: run twice against the local stack, the second run
# touched zero providers.
#
# If the target Keycloak sits behind a Cloudflare Access application, also set CF_ACCESS_CLIENT_ID
# and CF_ACCESS_CLIENT_SECRET to a service token that application accepts.
set -euo pipefail

KC_REALM="${1:-axonia}"
KC_ADMIN_REALM="${KC_ADMIN_REALM:-master}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"

# Must equal KeycloakIdentityBrokerAdapter.CONNECTION_KEY. Duplicated rather than shared for the same
# reason that constant's own javadoc gives for not deriving it from the alias at runtime: this script
# and the backend are different builds, and nothing here can see the Java constant drift. Unlike the
# runtime authenticator, this is a one-shot script a human reads before every run, so the duplication
# is caught by rereading this comment rather than by a compiler.
CONNECTION_KEY="axonia.connection"

# SsoAliases.DERIVED_MARKER, copied for the same reason. See the header for why parsing it here, in a
# one-shot repair over aliases that already exist, is acceptable where the runtime never may.
DERIVED_MARKER="--"

# Same bounds as configure-first-broker-login.sh, for the same reason: this is Admin API traffic
# against a server that may be cold or unreachable, and an unbounded hang here is a silent stall
# rather than a fast, named failure.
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
  || die "KC_BASE_URL is unset or empty. Set it to the Keycloak you actually mean to reconfigure, for example KC_BASE_URL=https://<keycloak-host> for production or KC_BASE_URL=http://localhost:8081 for the local compose stack. There is no default on purpose: this script rewrites identity-provider config on deployed realms, and a wrong-but-reachable target would report success while the realm you meant to fix stayed exactly as it was."

curl -fsS -o /dev/null --max-time 5 --config <(access_header_file) \
  "${KC_BASE_URL}/realms/${KC_ADMIN_REALM}/.well-known/openid-configuration" 2>/dev/null \
  || die "Keycloak not reachable at ${KC_BASE_URL}. Set KC_BASE_URL to the target deployment."

API="${KC_BASE_URL}/admin/realms/${KC_REALM}"
jget() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" 2>/dev/null; }
urlenc() { python3 -c 'import sys,urllib.parse; print(urllib.parse.quote(sys.argv[1], safe=""))' "$1"; }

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

# The four-way decision from the header (already marked / org-linked / alias shape / social broker),
# applied to one provider. Takes that provider's own JSON representation on stdin - which already
# carries `organizationLinks` when linked, so no extra call is needed - and prints one line: a reason
# keyword, a tab, then the connection value. That value is empty for a skip, and for a provider that
# is already marked it is the value ACTUALLY STORED in its config rather than one re-derived from its
# alias, because the whole point of that branch's log line is to tell an operator what is there.
#
# The read-back in step 3 deliberately does NOT call this. It re-derives what every provider ought to
# carry from the alias and `organizationLinks` it reads back off the server, and compares. That is
# duplication on purpose, and the same shape configure-first-broker-login.sh's read-back takes: a
# verification that reuses the code which decided the writes can only ever agree with itself, and
# would pass straight over a classifier wrong in both places at once. Nothing enforces that the two
# stay in step: they are kept aligned by whoever reads this one-shot script before its next run, and
# the whole script is deleted once every environment has taken it.
classify_provider() {
  ALIAS="$1" CONNECTION_KEY="${CONNECTION_KEY}" DERIVED_MARKER="${DERIVED_MARKER}" python3 -c '
import json, os, sys

rep = json.load(sys.stdin)
alias = os.environ["ALIAS"]
connection_key = os.environ["CONNECTION_KEY"]
marker = os.environ["DERIVED_MARKER"]
config = rep.get("config") or {}

idx = alias.find(marker)
connection = alias[:idx] if idx != -1 else alias
org_linked = bool(rep.get("organizationLinks"))
hyphenated = "-" in alias

if connection_key in config:
    print("ALREADY_MARKED\t%s" % config[connection_key])
elif org_linked:
    print("MARK_ORG_LINKED\t%s" % connection)
elif hyphenated:
    print("MARK_ALIAS_SHAPE\t%s" % connection)
else:
    print("SKIP_SOCIAL\t")
'
}

# ---------------------------------------------------------------------------------------------
# 1. List every identity provider in the realm.
# ---------------------------------------------------------------------------------------------
note "Listing identity providers in realm '${KC_REALM}'"
PROVIDERS_JSON="$(kc_get "/identity-provider/instances")" \
  || die "Could not list identity providers of realm '${KC_REALM}' at ${KC_BASE_URL}. Check that the realm exists, and that ${KC_ADMIN_USER} has manage-identity-providers on it. Nothing was changed."
ALIASES="$(printf '%s' "${PROVIDERS_JSON}" \
  | python3 -c 'import sys,json; [print(p["alias"]) for p in json.load(sys.stdin)]')" \
  || die "Could not read the alias list back from the identity-provider listing. Nothing was changed."

if [ -z "${ALIASES}" ]; then
  ok "Realm '${KC_REALM}' has no identity providers at all. Nothing to backfill."
  exit 0
fi

# ---------------------------------------------------------------------------------------------
# 2. For each provider: classify it (see the header), then skip or mark it accordingly.
# ---------------------------------------------------------------------------------------------
# Every provider is read individually here, including the ones that turn out to be social brokers -
# unlike the alias-only version, a hyphen-free alias can no longer be skipped without first checking
# `organizationLinks`, and that field only appears on the single-provider (or bulk-list) representation,
# not from parsing the alias alone. The cost is a handful of extra GETs on a script that runs once
# against a realm; the alternative is trusting a guess where ground truth was one call away.
MARKED_ORG_LINKED_COUNT=0
MARKED_ALIAS_SHAPE_COUNT=0
ALREADY_MARKED_COUNT=0
SKIPPED_SOCIAL_COUNT=0

while IFS= read -r ALIAS; do
  [ -n "${ALIAS}" ] || continue

  PROVIDER_JSON="$(kc_get "/identity-provider/instances/$(urlenc "${ALIAS}")")" \
    || die "Could not read provider '${ALIAS}' back from realm '${KC_REALM}'. Nothing was changed for it; re-run."

  CLASSIFICATION="$(printf '%s' "${PROVIDER_JSON}" | classify_provider "${ALIAS}")" \
    || die "Could not classify provider '${ALIAS}'. Nothing was changed for it."
  REASON="${CLASSIFICATION%%$'\t'*}"
  CONNECTION="${CLASSIFICATION#*$'\t'}"

  case "${REASON}" in
    ALREADY_MARKED)
      ok "'${ALIAS}' already carries the marker (${CONNECTION_KEY}=${CONNECTION}), leaving it as it is"
      ALREADY_MARKED_COUNT=$((ALREADY_MARKED_COUNT + 1))
      continue
      ;;
    SKIP_SOCIAL)
      note "Skipping '${ALIAS}': not linked to an Organization and no Organization-prefix hyphen - a realm-level social broker"
      SKIPPED_SOCIAL_COUNT=$((SKIPPED_SOCIAL_COUNT + 1))
      continue
      ;;
    MARK_ORG_LINKED)
      note "Marking '${ALIAS}' with connection '${CONNECTION}' - linked to an Organization"
      ;;
    MARK_ALIAS_SHAPE)
      note "Marking '${ALIAS}' with connection '${CONNECTION}' - not linked to an Organization, but the alias carries an Organization-prefix hyphen"
      ;;
    *)
      die "Unexpected classification '${REASON}' for '${ALIAS}'. Nothing was changed for it."
      ;;
  esac

  # The FULL representation just read is PUT straight back with exactly one key added to `config`.
  # Every other field - `clientSecret` among them, arriving here as the masked `**********` sentinel
  # - travels through untouched. See the header for why that mask is safe to round-trip on this
  # Keycloak version: it was measured, not assumed.
  printf '%s' "${PROVIDER_JSON}" \
    | CONNECTION_KEY="${CONNECTION_KEY}" CONNECTION="${CONNECTION}" python3 -c '
import json, os, sys
rep = json.load(sys.stdin)
rep.setdefault("config", {})[os.environ["CONNECTION_KEY"]] = os.environ["CONNECTION"]
json.dump(rep, sys.stdout)
' \
    | curl -fsS "${CURL_LIMITS[@]}" -o /dev/null -X PUT "${API}/identity-provider/instances/$(urlenc "${ALIAS}")" \
        --config <(auth_header_file) \
        -H 'Content-Type: application/json' --data-binary @- \
    || die "Could not PUT the marker onto '${ALIAS}'. Every field but 'config.${CONNECTION_KEY}' was sent back unchanged from what was just read, so this is a write failing rather than a lost field; re-run, which is safe."
  ok "Marked '${ALIAS}'"
  if [ "${REASON}" = "MARK_ORG_LINKED" ]; then
    MARKED_ORG_LINKED_COUNT=$((MARKED_ORG_LINKED_COUNT + 1))
  else
    MARKED_ALIAS_SHAPE_COUNT=$((MARKED_ALIAS_SHAPE_COUNT + 1))
  fi
done <<< "${ALIASES}"

note "Marked $((MARKED_ORG_LINKED_COUNT + MARKED_ALIAS_SHAPE_COUNT)) (${MARKED_ORG_LINKED_COUNT} org-linked, ${MARKED_ALIAS_SHAPE_COUNT} by alias shape), already marked ${ALREADY_MARKED_COUNT}, skipped ${SKIPPED_SOCIAL_COUNT} social broker(s)"

# ---------------------------------------------------------------------------------------------
# 3. Read every provider back. A silent no-op is exactly the failure this script exists to prevent.
# ---------------------------------------------------------------------------------------------
note "Reading every identity provider back to confirm the marker landed"
FINAL_PROVIDERS_JSON="$(kc_get "/identity-provider/instances")" \
  || die "Could not read the identity providers of realm '${KC_REALM}' back. The writes above may have landed; re-run this script to find out - it is safe."

FINAL_PROVIDERS_JSON="${FINAL_PROVIDERS_JSON}" CONNECTION_KEY="${CONNECTION_KEY}" DERIVED_MARKER="${DERIVED_MARKER}" \
  python3 - <<'PY' || die "Realm '${KC_REALM}' did not come back with every provider correctly marked."
import json, os, sys

providers = json.loads(os.environ["FINAL_PROVIDERS_JSON"])
connection_key = os.environ["CONNECTION_KEY"]
marker = os.environ["DERIVED_MARKER"]
problems = []

for p in providers:
    alias = p["alias"]
    config = p.get("config") or {}
    actual = config.get(connection_key)
    org_linked = bool(p.get("organizationLinks"))
    hyphenated = "-" in alias

    if not org_linked and not hyphenated:
        # A realm-level social broker by the same rule the loop above used: must NOT carry the marker,
        # in either direction - not because this script added it, and not because it was already there
        # for some other reason.
        if actual is not None:
            problems.append("%r is not linked to an Organization and has no Organization-prefix hyphen "
                             "(a realm-level social broker) but carries %s=%r - it must never be marked"
                             % (alias, connection_key, actual))
        continue

    idx = alias.find(marker)
    expected = alias[:idx] if idx != -1 else alias
    if actual != expected:
        problems.append("%r (organizationLinks=%r) carries %s=%r, expected %r"
                         % (alias, p.get("organizationLinks"), connection_key, actual, expected))

if problems:
    print("\n".join("  " + p for p in problems), file=sys.stderr)
    sys.exit(1)

print("  %d provider(s) verified: every customer connection carries its connection marker, every "
      "social broker carries none" % len(providers))
PY

cat <<EOF

$(ok "Done.")

  Realm '${KC_REALM}' now carries '${CONNECTION_KEY}' on every identity provider that belongs to a
  customer connection, backfilled from the alias it was already provisioned with. Realm-level social
  brokers ('google', 'github') were left alone, as they must be.

  This is a one-shot repair. Once every environment has been run through it, delete this script - see
  the one-shot list in backend/keycloak/README.md.
EOF

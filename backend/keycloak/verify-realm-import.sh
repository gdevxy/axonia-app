#!/usr/bin/env bash
# Asserts that the imported dev realm yields the token shape the product reads.
#
# The realm files are not meaningfully unit-testable: their correctness is established by importing
# them. Run this after any change to the user profile or the `profile` client scope.
#
# Declaring `profile` replaces Keycloak's built-in scope wholesale rather than merging with it, so a
# mapper omitted from the override is simply gone. The picture assertion below is the guard: without
# it, dropping that mapper would break every avatar in the product silently.
#
# Requires the stack from compose.yaml. Force-recreate keycloak first so the realm re-imports:
#   docker compose -f compose.yaml up -d --force-recreate keycloak
set -euo pipefail

KC=${KC:-http://localhost:8081}

tok() {
  curl -sf -X POST "$KC/realms/master/protocol/openid-connect/token" \
    -d client_id=admin-cli -d username=admin -d password=admin -d grant_type=password |
    python3 -c 'import sys,json; print(json.load(sys.stdin)["access_token"])'
}

echo "== user profile =="
curl -sf -H "Authorization: Bearer $(tok)" "$KC/admin/realms/axonia-dev/users/profile" | python3 -c '
import sys, json
attrs = [a["name"] for a in json.load(sys.stdin)["attributes"]]
print("  attributes:", attrs)
assert "displayName" in attrs, "displayName is not declared"
assert "entra_tid" in attrs, "entra_tid is not declared: Entra directory ids are silently discarded on import"
# firstName/lastName ARE declared, and deliberately: SAML brokering writes them. What must not
# happen is either one reaching the token as given_name/family_name, which the claims block below
# asserts on the thing that actually matters.
'

echo "== alice token claims =="
curl -sf -X POST "$KC/realms/axonia-dev/protocol/openid-connect/token" \
  -d client_id=axonia-frontend -d client_secret=local-dev-client-secret \
  -d username=alice -d password=password \
  -d grant_type=password -d "scope=openid profile email" |
  python3 -c '
import sys, json, base64
p = json.load(sys.stdin)["access_token"].split(".")[1]
p += "=" * (-len(p) % 4)
c = json.loads(base64.urlsafe_b64decode(p))
for k in ("name", "preferred_username", "picture", "email", "given_name", "family_name"):
    print("  %-20s = %r" % (k, c.get(k)))
assert c.get("name") == "Alice Anderson", "the name claim is not the display name"
assert c.get("picture"), "no picture claim: the profile scope override dropped the avatar mapper"
assert c.get("preferred_username") == "alice", "no preferred_username: JwtClaimsReader loses its fallback"
assert c.get("given_name") is None, "given_name should be gone"
assert c.get("family_name") is None, "family_name should be gone"
'

echo "== user profile declares groups (multivalued) + picture =="
curl -sf -H "Authorization: Bearer $(tok)" "$KC/admin/realms/axonia-dev/users/profile" | python3 -c '
import sys, json
attrs = {a["name"]: a for a in json.load(sys.stdin)["attributes"]}
print("  attributes:", list(attrs))
assert "picture" in attrs, "picture is not declared: avatar imports are silently discarded"
assert "groups" in attrs, "groups is not declared: enterprise group imports are silently discarded"
assert attrs["groups"].get("multivalued") is True, "groups must be multivalued or the import mangles"
'

echo "== groups claim still carries local group membership =="
curl -sf -X POST "$KC/realms/axonia-dev/protocol/openid-connect/token" \
  -d client_id=axonia-frontend -d client_secret=local-dev-client-secret \
  -d username=alice -d password=password \
  -d grant_type=password -d "scope=openid profile email" |
  python3 -c '
import sys, json, base64
p = json.load(sys.stdin)["access_token"].split(".")[1]
p += "=" * (-len(p) % 4)
c = json.loads(base64.urlsafe_b64decode(p))
print("  groups =", c.get("groups"))
assert c.get("groups") == ["axonia-org-admins"], "local group membership must still reach the groups claim"
'

echo "== both groups mappers present on axonia-frontend =="
curl -sf -H "Authorization: Bearer $(tok)" "$KC/admin/realms/axonia-dev/clients?clientId=axonia-frontend" | python3 -c '
import sys, json
client = json.load(sys.stdin)[0]
names = [m["name"] for m in client.get("protocolMappers", [])]
print("  protocolMappers:", names)
assert "groups-from-attribute" in names, "attribute-sourced groups emission is missing"
assert "groups" in names, "membership-sourced groups emission is missing"
'

echo "OK"

# Roadmap: Enterprise groups actually carry roles

- **Status:** Shipped
- **Stakeholders:** IT admins and CoP Leaders of an enterprise Organization (they bind a
  directory group to a role and expect their people to hold it); secondary: Enterprise
  Members (they arrive with the access their directory already says they have)
- **Theme:** Enterprise integration (access)
- **Date:** 2026-07-17

## Problem / Opportunity

An enterprise Organization connects its identity provider, sees its directory groups
listed, and binds one to a role.
Nothing happens.
No member ever holds the role, and nothing reports an error.

The binding half works: an admin can list groups and record a group-to-role binding, and a
member's roles are resolved from the `groups` claim their token carries.
What was meant to fill that claim from the customer's directory is the group mapper the
platform provisions on every SSO connection, and it has never worked.

This blocks the premise of enterprise onboarding: that an Organization's existing directory
decides who leads, who curates, and who simply belongs, without anyone re-granting it by
hand inside axonia.

## What is actually broken

Verified against the live Keycloak 26.6 on 2026-07-17, by driving a real broker login with
an upstream realm asserting a groups claim.
**Two independent silent failures are stacked**, and fixing either one alone leaves the
feature just as dead and just as quiet:

1. **The mapper type does not exist.**
   For OIDC the platform provisions `oidc-group-idp-mapper`, which is not among the mapper
   types Keycloak supports.
   Keycloak returns `201`, stores the unknown type verbatim, and never runs it.
   For SAML the provisioned `saml-role-idp-mapper` is real but binds one asserted attribute
   *value* to one named role; it has no notion of reflecting a whole groups assertion.
2. **Even the correct mapper is discarded.**
   Swapping in `oidc-user-attribute-idp-mapper` still imported nothing.
   Keycloak 26's declarative user profile has `unmanagedAttributePolicy: None`, and the
   realm declares only `username`, `email`, `displayName`.
   Any attribute the profile does not declare is dropped without complaint.
   Declaring `groups` as a multivalued attribute made the import land.

The second failure is the one worth carrying into the design.
The email and display-name importers work only because `displayName` happens to be
declared.
Correcting the mapper type on its own would have looked like a fix, passed review, shipped,
and changed nothing.

## Direction

The IdP's only job should be to assert groups.
Neither Datadog nor Confluent tries to reflect a customer's group graph as membership
inside its own directory, and that mirroring is exactly what has no working mapper and what
pushed earlier drafts of this item toward either a mapper-per-group (which no rename
survives) or a custom IdP plugin.
Both instead read what the assertion carries and match it against rules the product owns.

That is available here with no new architecture, and it is verified end to end:

- Import the asserted groups to a **user attribute** (`oidc-user-attribute-idp-mapper`, and
  `saml-user-attribute-idp-mapper` for SAML, which differ only by config key as the email
  and name importers already do).
- **Declare that attribute** as multivalued in the realm's user profile, or the import is
  discarded.
- Emit it with `oidc-usermodel-attribute-mapper`, `multivalued: true`.

The resulting claim is byte-identical to what the current group-membership mapper produces
with `full.path=false`.
**No change is needed to how roles resolve**: the authorization gate, the `groups` claim
contract, and the existing bindings all keep working unchanged.
The keys already line up, since a binding's `subject_id` and a directory group's
`reconciliation_key` are the same value by construction.
This is a provisioning fix, not a change to the access model.

The failure should also stop being invisible.
Keycloak exposes the supported mapper types per connection, so provisioning can verify what
it posts instead of trusting a `201`, and it should equally check that the user profile
declares the attributes it imports, since that is the failure that actually bites.
A connection that provisions a mapper the IdP will never run must not report itself
healthy.

## Open question

**Local and social groups.** The `groups` claim is currently produced from Keycloak group
membership, and at least one seeded account holds its access that way. Sourcing the claim
from the imported attribute instead would break that. The claim needs to carry both
sources, or those groups need to move to the attribute. This is the one real decision left
and it belongs in the design.

## Notes

Found while removing the profile form from social sign-in.
That work corrected the email and display-name mappers on the same code path, and
deliberately left the group mapper alone: it is dead for reasons a config change cannot
fix, and repairing it in passing would have made it look addressed while remaining just as
dead.

SCIM already syncs directory group membership into axonia's own database
([[docs/roadmap/0006-enterprise-foundation]]), and the admin console reads a user's
group-derived roles from there, which is why the console can show a role the gate denies.
That does **not** make SCIM the resolution path: both Datadog and Confluent support SSO
without SCIM (Datadog gates SCIM behind plan tiers; Confluent drives group mapping purely
from the assertion), so requiring it here would be off-market and would leave the smallest
customers unable to use roles at all.
The synced membership is still worth remembering as the answer to the Entra claim-overage
case that `CurrentToken` documents and `GroupClaimMapper` was built for and never wired to,
where both vendors have to fall back on a directory call and axonia would not.
Supplement, not replacement.

Confluent grants no group-mapped permissions to API keys, which is the same constraint
axonia's personal access tokens already have.
Worth confirming as a deliberate decision rather than quietly changing.

Scope note: this affects enterprise SSO connections only.
Organization isolation does not depend on it.
The realm's user profile is realm-as-code ([[docs/roadmap/0031-production-deployment]]), so
the declaration ships there, and realm-import changes have traps the Java gate passes
straight through: `backend/keycloak/verify-realm-import.sh` guards them.

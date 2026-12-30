# Roadmap: Enterprise go-live: production Keycloak & live Entra federation

- **Status:** Shipped
- **Stakeholders:** Leadership / Sponsor (primary) · Company IT / Security (gatekeeper) · DevOps (owner of the operational half)
- **Theme:** Enterprise / platform
- **Date:** 2026-07-03

> **Why this exists.** [[docs/roadmap/0006-enterprise-foundation]] shipped the application half of enterprise readiness: the SSO connection model, Keycloak identity brokering (OIDC and SAML), SCIM 2.0, database-enforced Organization isolation and the Entra-specific plumbing.
> This item is the remaining half: what lies between "runs in dev" and "a real company signs in with its own identity provider".

## Problem / Opportunity

The domain modelling was done and a company could still not connect its Microsoft Entra directory and have its people sign in.
What was missing was an operated Keycloak, a way to bring a company in, and the last pieces of the Entra path.

## How the integration works

axonia does not trust Azure directly.
Keycloak is axonia's single, stable token issuer, and the company's Entra tenant plugs in behind it as a brokered identity provider, connected by the company's own administrator through the **Login methods** console.

```
Employee → axonia → Keycloak (the one issuer axonia trusts)
                       └─ brokers to → the company's Microsoft Entra ID (OIDC / SAML)
```

## What was decided

- **`sso_connection` is the source of truth for an Organization's identity provider.**
  The connection carries its provider kind and its `aadTenantId`, declared in the console on create and on edit.
  Before that, the Entra tenant was one global setting, so a second Entra company would have been shown the first one's groups, and onboarding a company needed a redeploy.
- **Group overage is supplemented, not detected.**
  Entra omits the group claim for a member of more than roughly 200 groups, and the gate would then deny silently.
  The SCIM-synced directory backs the claim in that case; the assertion stays the primary source.
- **The Group access page warns about provisioning scope.**
  Binding a role to a group outside the company's SCIM scope grants nothing to a member whose claim was omitted, and axonia cannot tell which groups are in scope.
- **An Organization starts with one bootstrap administrator, not with a directory group.**
  Binding Owner to a group could not work, because nobody could sign in with that group before the directory was federated, and federating needs an Owner.
  Provisioning creates one administrator with no password and mails a link to set one; that person then configures SSO and SCIM, and axonia never handles a company's credential.
- **SAML is the recommended path.**
  Its trust rests on a public signing certificate, so there is no credential to hold or renew.
  Entra over OIDC stays supported.
- **Graph access is one multi-tenant app registration.**
  It holds the application permissions `GroupMember.Read.All` and `ProfilePhoto.Read.All` ([[docs/roadmap/0023-entra-graph-avatar-sync]]) and uses client credentials, so each company's Global Administrator grants consent once for its own tenant.
  There is never one credential per company.

## What was measured

- Keycloak's `defaultScope` is the scopes of an OIDC identity provider: one carrying `defaultScope: "yes"` sent `scope=openid+yes` to its authorization endpoint.
  Keycloak prepends `openid` whatever the field holds, and everything past it comes from that field alone, so a connection with no scopes leaves the email, display name and picture importers with no claim to read.
  The console sends `openid email profile` for that reason.
- Keycloak accepts and persists a SAML identity provider whose `saml-user-attribute-idp-mapper` mappers use the `attribute.name` key.

## Follow-up: a realm that exists does not follow the realm file

A realm is imported only when it does not exist yet, and must never be overwritten, because that would delete the SSO connections companies created at runtime.
So a later change to `axonia-realm.json` reaches no existing realm, and nothing reports the difference.
Each such change needs an idempotent script against the Admin API as well, which `backend/keycloak/README.md` describes.

## Success signal

A company's IT administrator opens **Login methods**, connects their Microsoft Entra ID, and their people sign in with corporate credentials, landing in the right Organization with their directory groups resolving to the right roles, also for somebody in more than 200 groups.

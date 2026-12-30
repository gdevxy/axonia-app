# ADR-0014: Enterprise identity is configured in the customer's tenant; axonia holds one multi-tenant Graph app

- **Status:** Accepted
- **Date:** 2026-07-22
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Enterprise identity is **configured in the customer's own directory, not handed to axonia as credentials to keep**.
A customer sets up two things inside their own Entra tenant: a federation for sign-in (SAML or OIDC, brokered downstream by axonia's central identity provider per [[docs/product/identity.md]]'s identity-provider brokering) and SCIM provisioning that pushes their users and groups to axonia.
axonia stores each connection's *shape* - protocol, provider kind, display name, directory tenant id, the email domains it serves - and **never persists its secrets** (the OIDC client secret and SAML signing keys are passed straight to Keycloak and dropped), which `SsoConnectionService` already enforces.

**axonia maintains exactly one credential of its own: a single multi-tenant Entra app registration, `Axonia-Graph`.**
It requests two Microsoft Graph *application* permissions and no others - `GroupMember.Read.All` for directory group discovery and `ProfilePhoto.Read.All` for avatar sync - and each customer grants it admin consent in their own tenant.
It is the only way axonia calls Graph, and the customer tenant it acts against comes from each Organization's SSO connection, not from deployment configuration.
There is no per-customer app registration and no customer-held secret for axonia: a customer consents to axonia's one app rather than building and rotating one for us.

**Enterprise users are SCIM-provisioned and have no native password in axonia's realm.**
Everyone signs in through their own company's identity provider; axonia mints no local password account for an enterprise person, so there is no password path to protect, lose, or lock out.

This refines, and does not supersede, [[docs/adr/0012-enterprise-organizations-are-provisioned.md]] and [[docs/adr/0013-group-bindings-authored-by-value-directory-enumeration-optional.md]].
Their core decisions still hold in full: an Organization is provisioned by an operator and its first Owner binds to a directory group (0012), and a group binding is authored by value with directory enumeration as an optional enhancement layered on the `Axonia-Graph` app (0013).
This ADR records the federation and credential topology those decisions assume but never wrote down on its own.

## Context

The enterprise identity model was carried implicitly across several roadmap items and two ADRs, and where it surfaced explicitly it was described in a way that no longer matches how the product actually federates.
Two roadmap items were written against an older reading of it, and both exist only because of assumptions this decision removes.

[[docs/roadmap/0033-edit-an-sso-connection-without-re-entering-its-secret.md]] assumed the load-bearing credential is a customer's **OIDC client secret** that axonia cannot store and therefore must have re-typed on every edit - a hazard that turns a cosmetic change into an outage.
[[docs/roadmap/0034-separate-sso-enforcement-from-sso-configuration.md]] assumed a **native, password-holding bootstrap administrator** whose email sits inside the federated domain, so that enabling a connection silently removes the only password path into the account that can repair it.

Neither assumption describes the model the product settled on.
Sign-in federation is configured customer-side (SAML metadata or an OIDC provider in the customer's Entra), not a secret axonia is meant to hold and replay; group discovery and avatar sync run through the separate consented `Axonia-Graph` app, not through a per-connection secret; and enterprise people are SCIM-provisioned with no native password at all.
The forcing motivation was to keep credentials off the customer's plate - avoiding extra credentials for the customer to maintain and rotate is what "Axonia-Graph as a single multi-tenant app the customer merely consents to" buys - and to keep axonia's own credential surface to one app it controls rather than one secret per customer it can neither see nor store safely.
This mirrors the posture of vendors like GitHub Enterprise Managed Users, where the enterprise's directory is the authority and the vendor holds a single application the customer authorises, rather than a pile of customer secrets.

Writing this down is what lets 0033 and 0034 be retired honestly: they are not deferred work, they are questions the chosen topology answers by construction.

## Consequences

- Roadmap items [[docs/roadmap/0033-edit-an-sso-connection-without-re-entering-its-secret.md]] and [[docs/roadmap/0034-separate-sso-enforcement-from-sso-configuration.md]] are marked **Superseded** by this ADR: there is no per-connection OIDC client secret to re-enter on edit, and no native-password administrator to lock out.
- Onboarding a customer is a customer-side act plus one consent: configure SAML (or OIDC) and SCIM in their own Entra, assign the provisioning-scope groups, and grant admin consent to the `Axonia-Graph` multi-tenant app. There is no app registration for the customer to build for axonia.
- axonia's Graph credential surface is a single app registration and secret it rotates itself, not one per customer. Adding a customer adds a consent, not a secret.
- Directory group discovery and avatar photo sync are the only capabilities that depend on the `Axonia-Graph` consent; per ADR-0013 they degrade to plain value entry and no-photo when it is absent, rather than failing.
- [[docs/roadmap/0035-route-every-email-domain-a-connection-declares.md]] is unaffected and stays open: multi-domain routing correctness is orthogonal to who holds which credential.

## Trade-offs

- The model depends on a single multi-tenant app with two broad *application* Graph permissions that every customer must admin-consent to. A customer unwilling to grant application-level Graph access to a shared vendor app has no lighter option here; they lose group discovery and avatar sync rather than getting a narrower grant.
- A single shared app registration is a single credential whose compromise or misconfiguration reaches every consenting tenant at once. That blast radius is the price of not scattering a secret per customer, and it puts the rotation and protection of that one secret squarely on axonia.
- No native passwords means no break-glass local login. Recovery from a customer's broken identity provider depends on the customer fixing their own directory or on operator intervention, consistent with ADR-0012's operator-provisioning stance; axonia deliberately keeps no independent password door.
- SAML metadata is still re-supplied wholesale when a connection is edited, so retiring 0033 removes the OIDC-client-secret re-entry hazard specifically, not every possible edit side effect. The residual is a metadata overwrite on a deliberate edit, not a silent outage from a blank required field, and it is smaller than the failure 0033 was raised against.

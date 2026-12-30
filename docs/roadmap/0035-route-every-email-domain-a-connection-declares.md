# Roadmap: Route every email domain a connection declares

- **Status:** Shipped
- **Stakeholders:** Customer IT admin (primary, they declare the domains and field the complaints); Members of the unrouted domain (they cannot sign in the way they were told to); DevOps (the failure was silent, so it arrived as "SSO is broken" with no error to search for)
- **Theme:** Enterprise integration (identity)
- **Date:** 2026-07-20

> **Why this existed.** Found during the live Entra tenant walk (2026-07-20).
> Fixing the SAML broker configuration established that email-domain routing works.
> It worked for exactly one domain per connection.

## Problem

The Add SSO connection form asked for "Email domains (comma-separated)", and the connection stored
all of them.
Keycloak's routing key, `kc.org.domain`, is **singular**.

So a connection declaring `acme.com` and `acme.co.uk` bound only the first.
Members whose address sat in the second were never redirected to their identity provider: they
fell through to the login form and saw a password prompt for an account that has no password.

The failure was silent in both directions.
The member got no error explaining that their domain was not federated.
The administrator saw a connection reporting healthy, because verification asserted the same
single domain that provisioning wrote, so the connection was internally consistent while covering
a fraction of the people it claimed.

## What was measured

Two live probes against `quay.io/keycloak/keycloak:26.6` settled the design, replacing the
assumptions this item was written on.

| `kc.org.domain` | first domain | second domain |
| --- | --- | --- |
| the first declared domain (what axonia wrote) | routed | not routed |
| both, comma-joined | rejected, HTTP 400 | n/a |
| `ANY` | routed | routed |
| unset or empty | not routed | not routed |

- The field holds exactly one name. A comma-joined value is refused with `Domain does not match any domain from the organization`, because Keycloak validates it against the Organization's registered domains on every write.
- `OrganizationDomainModel.ANY_DOMAIN` is the literal string `ANY`, a genuine wildcard over the Organization's domains.
- But `OrganizationAuthenticator` ends its wildcard match with `findFirst()`, so two providers set to `ANY` in one Organization route arbitrarily, with no way to disambiguate them.

A second probe found a defect this item had not anticipated: `reconcileDomains` replaced the
Organization's whole domain list with the domains of whichever connection was written last, and
when a domain leaves that list Keycloak **strips `kc.org.domain` from every provider referencing
it**. Adding a second connection therefore deleted the first connection's routing configuration
server-side while axonia's own row still claimed to cover that domain.

## What shipped

One Keycloak identity provider per routable domain, each carrying its own exact `kc.org.domain`.
`ANY` is never used.

This is the shape Auth0 and Microsoft Entra use, and the invariant every established platform
guarantees: the mapping from an email domain to an identity provider is a function. Auth0 gives a
connection a list of domains, WorkOS makes domains globally unique on the Organization, Okta
disambiguates with an explicitly ordered rule list, Entra federates a domain to exactly one
provider. None of them leaves the choice to an arbitrary first match.

- A new `sso_connection_domain` table maps each routable domain to the alias serving it, with `UNIQUE (domain)` stating the partition rule as a constraint.
- The Organization's domain list is now the union across every connection the Organization has, so one connection's write can no longer unroute another's.
- Aliases are permanent, so the design is strictly additive: a connection keeps the alias it was created with, and only new domains get new ones. No existing member was unlinked.
- Verification checks every route and names the failing domain, so a connection covering a fraction of the people it claims cannot report healthy.
- Retired providers are deleted only after a healthy verdict, and only when the customer stops declaring the domain. A lapsed DNS proof stops routing and deletes nothing.
- A sign-in arriving on any of a connection's aliases resolves to that connection.
- The admin console marks each declared domain by whether it is actually routing, read from the routes provisioned rather than from the Organization's proved-domain list.
- Two drives sign in through a real browser at a real Keycloak, one per defect, so a regression fails the build rather than reaching a member.

## The open questions, answered

- **Does Keycloak 26 support more than one routing domain per identity provider?** Only through the `ANY` wildcard, which cannot disambiguate two providers. Rejected in favour of one provider per domain.
- **If a connection fans out, what is the alias of each?** The connection keeps its original alias for the domain that already held it; each additional domain derives one from the base alias plus the domain, carrying a marker that a display-name-derived alias can never contain, so a derived alias can never collide with another connection's base alias.
- **Should an unrouted domain fail loudly at declaration rather than silently at login?** Yes, on the connection page. A domain that is declared and proved but not routing is a fault and the connection reports unhealthy naming it. A domain that is declared but not yet proved is not a fault: it is the ownership gate working, and the UI shows it as awaiting DNS.
- **What should a member in a declared but unrouted domain see?** Keycloak's own password form, unchanged. Changing that screen is theme territory. The fix is that the situation stops arising for any domain the customer has proved.

## Success signal, met

A customer declares `acme.com` and `acme.co.uk` on one connection, proves both, and a member of
either domain typing their address is redirected to their identity provider.
A second connection on the same organization leaves the first one routing.
If axonia cannot route a declared domain, it says so on the connection page rather than at the
moment a member tries to sign in.

## What the drives proved

`MultiDomainRoutingIntegrationTest` types an address into the realm's identity-first sign-in and
reads where it lands, once per defect.
Removing each fix in turn confirmed the drives discriminate, and the two results were not the same.

Removing the per-route `kc.org.domain` failed at provisioning, not at sign-in: per-route
verification named the wrong domain before a browser was involved.
Removing the Organization-domain union failed only at sign-in.
Provisioning succeeded, verification reported healthy, and the drive found that adding the second
connection had stopped the first one routing - which is the original failure exactly, and the kind
of evidence no internal check produces, because the internal checks all agreed with each other
while the customer's members could not sign in.

## Still owed

- A collision on `UNIQUE (domain)` surfaces as a raw `DuplicateKeyException` rather than a `ConflictException`, so two connections racing for one domain answer 500 instead of 409.
- `ConnectionRoutes.assign` grants the base alias to the first domain only when the connection has no routes at all, which is weaker than it reads after a domain removal. Benign today because the base alias keeps a reservation row.
- **Fixed.** One provider per domain routed every declared domain but did not establish that a person crossing between two of a connection's domains stays one person: Keycloak links a brokered user per alias, so a company rename split every member into two, silently. [[docs/roadmap/0074-the-rename-that-made-a-stranger]] closed it by linking on the **upstream subject** rather than on the email address a rename destroys. Axonia now ships an authenticator inside Keycloak ([[docs/adr/0038-axonia-ships-a-keycloak-server-extension]]) that recognises a member arriving on any alias carrying the same `axonia.connection` marker the provisioning adapter writes, scoped to that one connection so it can only ever join two arrivals the customer's own directory already asserts are the same person. It is bound at realm level, so it reached every connection this item had already provisioned with no write against customer configuration at all, and the alias permanence rule above is untouched.

# Roadmap: The subject that was an address all along

- **Status:** Idea
- **Stakeholders:** Member (primary, they lose their history to a rename that was never about them); Customer IT admin (secondary, they run the domain migration and are given no warning); CoP Leader (secondary, their roster doubles under them)
- **Theme:** Enterprise / platform (identity)
- **Date:** 2026-09-08
- **Origin:** Found while walking an Entra SAML connection through a second domain. [[docs/roadmap/0074-the-rename-that-made-a-stranger]] shipped the linking that a domain migration depends on, and `AliasLinkingProbeTest.aSamlMemberArrivingOnASiblingAliasIsStillOnePerson` records the limit in its own javadoc. This item disputes one clause of that record.
- **Sibling:** [[docs/roadmap/0077-the-provider-did-not-change-only-the-domain-did]] covers the other half of the same migration, whether the second domain can be routed at all.
- **Follows:** [[docs/roadmap/0074-the-rename-that-made-a-stranger]]

## Problem / Opportunity

Roadmap 0074 made a renamed person stay one person, by linking on the upstream subject across the sibling aliases of one connection.
`SiblingLinkAuthenticator.java:45` reads that subject from `BrokeredIdentityContext.getId()`, which Keycloak fills from the `sub` claim for OIDC and from the assertion's NameID for SAML.

For an axonia SAML connection, that NameID is the member's email address.
`SsoProviderConfigMapper.java:72-73` pins `principalType` to `SUBJECT` and `nameIDPolicyFormat` to the SAML 1.1 emailAddress URN on every SAML connection axonia provisions.
So on SAML the linking key is the address, and a domain migration changes the address.
The link misses, the member falls into first broker login, matches no existing local user because their address changed too, and is created as a new person with a new subject.

That is the exact failure 0074 was written to end, still open for SAML connections.

The limit is already recorded, honestly, in `AliasLinkingProbeTest.java:376-381`.
One clause of that record is wrong:

> the NameID format is a customer-owned setting on a customer-owned identity provider that axonia neither sets nor can override

Axonia sets it, on line 73 of `SsoProviderConfigMapper`, on every SAML connection it provisions.

## What was measured

Driven against a real Keycloak, in `AliasLinkingProbeTest`, on two new pairs of SAML aliases built the way `SsoProviderConfigMapper` provisions one.
The pair roadmap 0074 left behind asks its upstream for a persistent NameID, which is what let it show subject linking working on an opaque identifier and is a shape no axonia connection has.

- **The failure happens.** `aRenamedSamlMemberWhoseNameIdIsTheirAddressBecomesTwoPeople`: one upstream account, renamed in place, arriving on the sibling alias of the same connection, completes sign-in as a second person.
  No interruption, no error, no screen.
  The drive reads both federated links back: the arriving person is joined on the new address, and the member they used to be is still there, joined on the address their company no longer has.
- **The linking key really is the address.** `aSamlMemberWhoseNameIdIsTheirAddressIsRecognisedOnASiblingAlias` reads the recorded upstream id off the federated link and finds the member's email address, character for character.
  With the address unchanged that pair links across siblings correctly, so the rename is the only thing left that can have caused the split above.
- **The failure is escapable, and not by changing the NameID.** `aRenamedSamlMemberIsOnePersonWhenThePrincipalIsAnAttribute` runs the same rename with one config key different: `principalType` moved from `SUBJECT` to `ATTRIBUTE`, pointed at an id the upstream asserts as an ordinary attribute.
  Same entity, same emailAddress NameID, same address in the assertion.
  The member stays one person, joined on the asserted id on both aliases.
- **What that shape costs is measured in the same drive.** It reads the brokered member's username back and finds the opaque id.
  Keycloak names a SAML arrival after whatever the alias treats as the principal, so moving the principal off the address moves the username off it as well.
- **The disputed clause is corrected where it was written.** `AliasLinkingProbeTest` no longer says the NameID format is a customer-owned setting axonia neither sets nor can override, and points instead at the drives measuring the shape it does provision.

The reading the item was born from still holds, and each claim still names its source.

- **Axonia requests the email NameID.** `SsoProviderConfigMapper.java:36` defines the SAML 1.1 emailAddress URN and `:73` writes it into every SAML connection's broker configuration.
- **The email does not come from the NameID.** `KeycloakBrokerMappers` imports it with a dedicated attribute mapper: `:132-134` reads Entra's `.../emailaddress` claim on an Entra SAML connection, `:81-82` reads the short `email` attribute on a generic one.
  So the NameID's only jobs are to key the federated link and to seed the Keycloak username, which is what makes the trade below as narrow as it is.

## Why it matters

Every SAML connection axonia brokers carries this.
Entra over SAML is a common path: `docs/roadmap/0076-the-credential-nobody-renewed` shipped a whole slice for Entra over SAML, and the provider catalogue offers "Microsoft Entra ID" as a SAML tile.

The blast radius is the one 0074 already documented.
Axonia keys a person on `(organization_id, user_id)` where `user_id` is the subject, and that subject is a column in eighteen tables of the baseline schema: memberships, contributions, loves, bookmarks, expertise signals, attendance, topics, votes, artifacts, personal tokens.
Under SCIM it is worse rather than better, for the reason 0074 gives: the address change arrives as a PATCH matched on `externalId`, updating the row's email but never its subject, so the directory keeps one row current while the product serves the other.

It also means [[docs/roadmap/0077-the-provider-did-not-change-only-the-domain-did]] is not sufficient on its own, and shipping it has made this sharper rather than softer.
Routing both domains at once is what makes a migration survivable, and an administrator who reads that a SAML connection now routes every domain it proves will reasonably conclude a migration is safe.
It decides which registration answers, not who the person on the other side turns out to be.

## The tension that decides the shape

The first reading of this item was that the NameID format has to change, and with it the enterprise application configuration of every customer who has already connected.
The drive says otherwise.
The choice is not between an email NameID and a persistent one; it is which value Keycloak treats as the principal, and that is a key on axonia's own side of the connection.

What is left to trade is narrower and, on one side, entirely internal.
A principal taken from the NameID buys a readable Keycloak username and costs a rename-stable identity.
A principal taken from an asserted attribute buys the stable identity and costs the readable username.
The email address is not part of the trade either way, because a mapper imports it.

That username is what an administrator sees on the account-linking screen, what the login form shows fixed above the password field, and what appears on Review Profile, which `docs/roadmap/0074` already flags as a rough edge for generic SAML.
An opaque id there is a real regression in how the product reads, paid to prevent a failure most customers will meet once or never.
Whether it has to be paid at all is the first open question below.

The other half of the trade is not internal and is the harder one.
An attribute principal only works if the customer's provider asserts a stable id, which Entra does and a generic SAML vendor need not, so the shape cannot be unconditional.

## What to answer first

Both of the questions this section opened with are answered, by drive rather than by reading.

- **Does the failure actually happen?** Yes.
  Driven at a real Keycloak on the provisioned shape, with a control that isolates the rename as the cause.
- **Is there a shape that survives it?** Yes, and it does not touch anything the customer configures.
  Moving the principal onto an asserted attribute is enough, measured on the narrowest possible difference from the shape provisioning writes.

Two remain, and neither can be settled against Testcontainers.
Both need a real Entra tenant.

- **Does Entra assert a stable id that axonia's provisioned mappers actually receive?** Entra emits `http://schemas.microsoft.com/identity/claims/objectidentifier`, and the premise 0074 rests on for OIDC is that it survives a UPN change.
  What has not been checked is whether that claim reaches the assertion axonia receives, under the enterprise application shape axonia asks customers to create, and whether it holds across a rename there.
  The drive stands an equivalent attribute in its place, so it proves the mechanism rather than Entra's behaviour.
- **What does Entra do with a persistent NameID request, if that route is wanted after all?** `SsoProviderConfigMapper.java:34` records that the wrong URN produces a persistent blob, which suggests the shape is reachable, but reachable by accident is not the same as configurable on purpose.

## Open questions

- **Can the username cost be bought back?** Keycloak ships `saml-username-idp-mapper`, which names a brokered member from an asserted attribute.
  If it can name them by their address while the principal stays on the stable id, the trade above has no user-visible cost left and the decision becomes easy.
  Not driven, and it should be, before anybody accepts the opaque username as the price.
- **Does an existing connection migrate?** This is now the dominant question rather than one of several.
  Changing the principal on a live connection changes every future subject, which is the same fragmentation this item exists to prevent, applied to everybody at once.
  Any change here needs a story for connections that already have members federated on an address, and none of the drives say anything about it.
- **What happens on a connection whose provider asserts no stable id?** A generic SAML vendor need not, so either the shape is conditional on what the metadata offers, or such a connection keeps the failure and the product says so.
- **Is this axonia's decision or the customer's?** Axonia pins the requested format and the principal; the customer's enterprise application decides what it asserts.
  A fix that only works when both agree needs to say what happens when they do not.
- **Should the console say which shape a connection is in?** An administrator planning a domain migration has no way to find out whether their members will survive it.
  `docs/product/identity.md` now records the limit; the console does not.
- **Does OIDC deserve the same check?** 0074 proved linking on the OIDC `sub` through the ordinary provisioned shape, so the answer is probably yes and already green.
  Worth stating rather than assumed, since this item exists because the SAML half was proved on a shape axonia does not ship.

## Success signal

A member on an Entra SAML connection provisioned the ordinary way changes email domain, arrives on the sibling alias, and is the same person, with the same subject and the same history.
The drive that proves it uses the NameID axonia actually provisions, not a fixture built to make the mechanism visible.
Whatever the fix costs elsewhere, in the username or in the configuration a customer has to get right, is written down where an administrator planning a migration can read it before they start.

# Roadmap: Never checked, and never reached

- **Status:** Shipped
- **Stakeholders:** Customer IT admin (primary, the one who configures the connection and reads its status) · Member (secondary, the one routed through it on every sign-in) · Leadership (secondary, the one asked to sign a security review)
- **Theme:** Enterprise integration
- **Date:** 2026-09-06
- **Decision:** [[docs/adr/0039-a-microsoft-issued-domain-is-proved-by-the-directory-that-issued-it.md]] · [[docs/adr/0036-the-edge-is-the-oauth-client.md]] (amended, for the test route)

## How this item is recorded

This one has no opportunity brief written ahead of the work.
The design was written, reviewed and shipped across three slices without anyone first opening a
roadmap file for it.
So this entry exists to record what shipped rather than to frame what was proposed, and it is
written after the fact, in the past tense, because that is what is true of it.

## Problem / Opportunity

The login methods console presented three co-equal cards with no narrative connecting them: a
connection card, a metadata card, and a domains card, each readable on its own and none of them
saying what the other two were for.
It used the word "Verified" for two unrelated facts, and asked an administrator for a domain
twice, once on the connection and once again as an Organization-level claim, without ever stating
that the first was inert until the second was proved.

Underneath the presentation problem sat a real dead end.
An Organization whose only domain was `*.onmicrosoft.com` could never sign in at all, because the
only proof of ownership axonia accepted was a DNS TXT record, and Microsoft operates the
`onmicrosoft.com` zone itself and delegates no part of a tenant subdomain to anybody.
There was no record such a customer could ever publish.

The chip that said "Verified" was the sharper defect of the two.
It asserted that Keycloak's broker configuration matched the spec axonia had asked for, nothing
more: no credential was tried, no sign-in happened, no domain was resolved.
A connection whose identity provider no longer existed could report "Verified" forever, and a
measurement taken for the design proved it: a connection reading "Verified" in the console
returned HTTP 502 at its own door, before a single credential was typed.

## Why it matters

Both defects fail the same customer at the same moment, on different axes.
A console that calls a broken connection "Verified" is a support incident wearing a passing health
check, discovered only when a member cannot sign in and an administrator looks at a screen that
insists everything is fine.
A domain that can never be proved ends the conversation before it starts, for exactly
the companies, large Microsoft 365 tenants that never bought a custom domain, who are otherwise the
easiest fit for an enterprise SSO connection.

## What shipped

Three slices, landed in sequence, each one shippable on its own and each leaving the product
working while the next one landed.

**Slice 1, the dead end.**

- Connection status is now derived from what a real sign-in found, not from whether Keycloak
  agrees with its own configuration: `Disabled`, `Not reachable`, `Reachable, routing nobody`, or
  `Live`.
  The broker consistency check still runs, but it is a detail under the Provider section now, which
  is what it always described.
- A brokered sign-in test reaches the connection over `kc_idp_hint` with no routing at all,
  authorised by a single-use ticket minted before the walk begins.
  The ticket exists because the test has to run in a browser holding no axonia session: Keycloak
  was measured, against 26.7.3, to refuse a second sign-in in a browser that already holds one
  rather than replace the first, so there is no administrator session in that browser to gate a
  write with.
- `*.onmicrosoft.com` domains became reachable.
  A domain is now proved by DNS, as every domain always was, or by the directory that issued it, a
  second path confined to `*.onmicrosoft.com` alone, because it is weaker than the DNS check rather
  than stronger.
  An earlier draft of the design claimed the pair was "strictly stronger than DNS"; that was false
  and was retracted after adversarial review found the actual asymmetry: publishing a TXT record
  needs control of a DNS zone, an administrative capability, while the tenant stamp needs only the
  ability to authenticate at the tenant, which any employee has.
  That retracted claim is not restated here.

**Slice 2, the page.**

- The three-card layout is gone.
  A connection is a guided walk while it is being built, Provider, Credentials, Connect, Sign-in
  test, Domains in that order, each step unlocked by the one before it, and becomes a section
  summary once it is live.
  A regression pulls it back to the walk and offers to resume at the failing step.
- The domain ask happens once, inside the walk, in the one place where its proof and its routing
  are both visible, rather than once on the connection and again on the Organization.
- The three standalone panels this replaced, the SP metadata card, the domains card, and the
  connection dialog, are deleted rather than kept alongside the walk.

**Slice 3, the catalogue.**

- `provider` became a real catalogue instead of a choice between Entra and everything else.
  The console offers three tiles: Microsoft Entra ID, Generic OIDC, Generic SAML.
  `OKTA` and `GOOGLE` are stored values with no tile, because neither has a preset that survives
  contact with a real customer yet.
- An Entra connection now costs one field, the directory (tenant) ID, with the issuer derived
  server side rather than typed in.
- A SAML paste can be read back before it is saved, through the `parse-metadata` endpoint that had
  existed on the backend with no caller until this slice gave it one.

## Known open edges

A shipped entry should name what is still true against it rather than smooth it over.

- **A SAML connection cannot prove a tenant.**
  Its signing certificate comes from an administrator's own paste, not from a directory axonia
  queried itself, so an Entra customer connecting over SAML keeps the DNS path only, and
  `*.onmicrosoft.com` stays unreachable for them.
  Closing that means fetching Entra federation metadata over HTTPS instead of accepting a paste,
  and belongs in its own item.
- **A refused sign-in test still leaves a trace.**
  Keycloak creates the arriving user before it refuses the sign-in, so a failed test leaves a user
  in the realm with no federated identity, who meets the account-linking screen on their next
  genuine sign-in.
- **Neither `OKTA` nor `GOOGLE` has a catalogue tile.**
  No preset exists for either that survives contact with a real customer, so neither is offered as a
  starting point and the generic OIDC and generic SAML forms stand in until one does.
  A connection to either vendor is still recorded against the value it belongs to.

## Success signal

An Organization whose only domain is `*.onmicrosoft.com` can complete a connection end to end: the
directory ID alone configures Entra, a real brokered sign-in over `kc_idp_hint` stamps the tenant
proof, the domain verifies against Microsoft's own discovery with no DNS record ever published, and
the connection reads `Live` because a sign-in actually succeeded, not because Keycloak agreed with
itself.

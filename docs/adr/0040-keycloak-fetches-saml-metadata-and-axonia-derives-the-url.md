# ADR-0040: Keycloak fetches SAML metadata, and axonia derives the URL

- **Status:** Accepted (amended 2026-12-30, see Amendments)
- **Date:** 2026-09-06
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0076-the-credential-nobody-renewed.md]]
- **References:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]]

## Decision

A SAML SSO connection's certificate rotation is delegated to Keycloak, not built in axonia.
The connection's `saml_metadata_url` column records the descriptor URL that was attempted, whether or not the fetch behind it answered.
Axonia hands Keycloak `metadataDescriptorUrl` and `useMetadataDescriptorUrl` for its own identity-provider config only for a URL this deployment has confirmed at least once: either the fetch on this write answered, or the row already carries a `metadata_confirmed_at` recorded against that same URL.
A URL that has never once answered is kept on the row and never reaches Keycloak.
"At least once" rather than "on this write" is load bearing in both directions.
Pointing Keycloak at an address axonia has never reached would discard the certificates the connection holds for one nothing has ever dereferenced.
Requiring the fetch to answer on every write is the mirror-image fault: the identity-provider config is replaced wholesale on each save, so omitting the two keys removes them, and an unrelated save made during a transient outage at the customer's endpoint would silently and permanently downgrade a rotating connection to the static certificate its body pasted, with the next day's sweep then reporting the connection healthy.
A confirmation is a fact about one URL and never about the connection, so repointing a connection at a different address drops the confirmation the old address earned rather than carrying it across.
Keycloak downloads and caches the validating certificates from that URL itself and refreshes them on its own schedule.
Axonia builds no certificate rotation sweep.
Axonia still fetches the same document once, at save, because Keycloak takes only certificates from that URL, and `idpEntityId` and `singleSignOnServiceUrl` still have to be written by axonia from parsing it.
A daily sweep re-fetches it again afterward, purely to record whether it still answers, never to read or write a certificate.
Only ENABLED connections are swept: a DRAFT is one Keycloak has never been told about, so nothing is validating anything against its URL, and stamping one would put a confirmed verdict on the console beside a connection that signs nobody in.
The sweep stamps `metadata_checked_at` on every attempt, with one deliberate exception: if the connection's descriptor URL is repointed to a different one while a fetch against the old URL is still in flight, the update that would stamp that attempt matches zero rows and the tick is left unstamped, rather than recording a confirmation against a URL the row no longer holds.

Which party may supply that URL differs by provider, and today that distinction lives at the API level: the console field that lets an administrator create either shape of connection ships in a later slice, not this one.
For `provider = ENTRA, protocol = SAML` the URL is derived server side from the directory id and the application id the connection already holds.
It is never accepted from a request.
A caller that supplies one anyway has it refused rather than overwritten, following the precedent `OidcIssuerSource` already set for the OIDC issuer.
For a generic SAML connection the URL is accepted from the request, and it is admitted only under a write-path shape check applied before it is stored: absolute `https`, no embedded userinfo, and a host that does not resolve to a private, loopback, link-local, any-local, multicast, or IPv6 unique-local address.
That check is `PublicHttpsUrl.require`, the same code the OIDC issuer write path in `SsoProviderConfigMapper` already goes through, reused rather than restated.
It requires every address the host resolves to be public, not merely the first, matching the runtime guard on axonia's own outbound fetches.
An update that does not restate the URL keeps the one the row already holds, the way one that does not restate the Entra application id keeps that.
There is deliberately no way to express a withdrawal: the request carries no sentinel separating "leave it alone" from "take it away", the console sends the pasted document and nothing else, and inventing one would make an absent field destructive.
An application id supplied on a generic SAML connection is refused rather than ignored, mirroring the refusal an Entra connection meets for supplying a URL.

The raw metadata document itself is still not stored, on either path.
V89's privacy reasoning is unchanged: a SAML descriptor may carry `<ContactPerson>` elements naming a real technical contact, and storing the document would make `sso_connection` personal data that `IdentityPersonalDataFootprint` does not declare.
Re-fetching by URL on demand is what makes storing the document unnecessary rather than merely inconvenient.

## Context

Every SSO connection axonia brokers rests on a credential that expires.
For SAML that credential is a signing certificate published by the directory, and it is the one half of the problem that can be rescued without a human, because the directory itself can be asked again.

Keycloak already does exactly that.
Its admin console message bundle documents `useMetadataDescriptorUrl` as downloading and caching the validating certificates from the given URL, with a "Reload keys" action to force a refresh, and documents the manual `signingCertificate` field as accepting multiple certificates separated by commas.
Measured against the Admin API directly, on Keycloak 26.7.3, on 2026-09-06: a SAML identity provider carrying `metadataDescriptorUrl` and `useMetadataDescriptorUrl` and no `signingCertificate` at all is accepted, HTTP 201, and both keys read back unchanged.
This slice turns that measurement into a standing test rather than a note, though the test pins acceptance and read-back rather than a captured status code.
`KeycloakSamlBrokerIntegrationTest` provisions exactly that shape against a real Keycloak container, through the same `upsertConnection` path axonia's own save uses, reads the stored config back, and separately asserts that Keycloak refuses the switch when `metadataDescriptorUrl` is removed from its config entirely, in its own words: "useMetadataDescriptorUrl needs a non-empty URL for metadataDescriptorUrl".
Building a certificate rotation sweep in axonia would therefore reimplement a feature Keycloak already ships, refreshing on a fixed schedule where Keycloak refreshes on its own.

The security question this raises is not whether to fetch the document, but who makes the outbound request.
Keycloak sits on the same private network as the backend.
When Keycloak dereferences a `metadataDescriptorUrl`, axonia's `PublicAddresses` guard never sees that request at all, because the guard only ever runs in front of axonia's own outbound calls.
A customer-supplied URL on that path would be a request-forgery surface axonia cannot see, let alone check, once Keycloak is the one resolving it.

For Entra, that surface is closed by removing the choice: the URL is built from the directory id and the application id, both of which the connection already holds for other reasons, so there is no customer-supplied URL on the Entra path to attack with.
A live Entra directory's tenant-wide federation metadata document carried 15 `KeyDescriptor use="signing"` elements; the same URL with `?appid=` scoped to one application carried 3.
That the app-scoped form is narrower than the tenant-wide one was measured twice, on two different directories.
Whether it is *required* was measured on 2026-09-07 against a throwaway app registration with SAML sign-on configured, and the answer is no: its app-scoped document carried 3 certificates, the tenant-wide one carried 5, and all 3 appeared in both.
For an application whose signing certificate Entra minted, the tenant-wide document is therefore a superset and would validate that application's assertions on its own.
The app-scoped form is kept regardless, because the case that measurement could not reach is the one the OIDC asymmetry is actually about: an app registration carrying a signing certificate the customer uploaded rather than one Entra minted, where the tenant key set cannot verify that application's tokens at `discovery/v2.0/keys?appid=`.
The app-scoped document is correct whether or not the tenant-wide one is a superset; the tenant-wide document is correct only for as long as it stays one.
The design is safe either way: a URL must serve parseable SAML metadata before axonia believes it, so an `?appid=` form that served nothing usable would leave the connection working on its already-stored certificates and would record `metadata_reachable = false` rather than break sign-in.
The same open question, with the same answer, is carried in the design spec rather than duplicated here.

For a generic SAML connection there is no directory id and application id to derive from, so the URL is accepted from the request, at the API level, ahead of whatever console surface a later slice adds for it.
Admitting it is gated by `PublicHttpsUrl.require`, the write-path shape check the OIDC issuer write path in `SsoProviderConfigMapper` already goes through for an OIDC connection's issuer.
Stating the rule once and reusing it is deliberate: a second implementation of the same three checks is the failure mode `SamlMetadataUrlSource`'s own javadoc warns against.
`PublicHttpsUrl` and axonia's own outbound fetches, `HttpOpenIdDiscovery` and `SamlMetadataSource`, all ask `PublicAddresses` the same question about what counts as a private, loopback, link-local, any-local, multicast, or IPv6 unique-local address, so that notion cannot drift between the write-time check and the fetch-time check that protects axonia's own requests.
`PublicHttpsUrl` and `OutboundFetchGuard`, which the two fetches share, remain two different pieces of code on purpose: `PublicHttpsUrl.require` throws and tolerates a host that does not resolve at all, because a DNS blip on a write should not fail a connection save, while `OutboundFetchGuard.fetchableOrNull` returns null and refuses to fetch a host that does not resolve, because there is nowhere to send that request.

One outbound fetch in axonia does not go through either shared path.
`ClaimUrlPhotoSource` fetches a claimed avatar photo, and the host it fetches from is admitted first by `AvatarHostPolicy`, an operator-configured allowlist with dot-boundary suffix matching, which `ClaimUrlPhotoSource`'s own javadoc names as the load-bearing control on that path.
Only once that allowlist admits a host does `ClaimUrlPhotoSource` run its own five-predicate address check (site-local, loopback, link-local, any-local, multicast) rather than asking `PublicAddresses`, and that inlined check is missing the IPv6 unique-local case (`fc00::/7`) `PublicAddresses.isPublic` was written to add.
`ClaimUrlPhotoSource`'s own javadoc calls that address check "belt-and-braces rather than the load-bearing control", for exactly this reason.
It is recorded here not as a load-bearing gap on that path, but because an auditor of axonia's SSRF surface should be told there are two implementations of "what counts as private" rather than one, so the second can be ranked correctly against the allowlist that actually carries that path, rather than mistaken for the same guarantee the first two share.

The write-path check carries residual limits of its own, recorded in `PublicHttpsUrl`'s own javadoc rather than invented for this document.
The check and the fetch it precedes are two separate acts in time, a write-time resolution and a request made later, so a host that resolves differently between the two is not caught; that is the general DNS rebinding shape.
Two literal address forms slip past the check for unrelated reasons.
The CGNAT range, `100.64.0.0/10`, slips because the JDK's `InetAddress` exposes no predicate for it at all, a genuine gap in what the check can ask.
A leading-zero octal IPv4 literal such as `0177.0.0.1` slips for a different reason: it is not a predicate failing to recognize a private address, it is the JDK's own resolver parsing the literal into a different address than other resolvers do.
Java strips the leading zero and reads the remainder as decimal, landing on `177.0.0.1`, a genuinely public address, while curl and glibc read the same literal as octal and land on `127.0.0.1`.
No predicate misjudges `177.0.0.1`; the two implementations disagree about which address the string names before any predicate runs, so adding a predicate cannot close this half of the gap.

Storing the raw metadata document instead of the URL was considered and rejected again, for the same reason V89 rejected it the first time.
A SAML descriptor is free to carry a `<ContactPerson>` naming a real person, and a document axonia keeps around is a document that has to be accounted for in `IdentityPersonalDataFootprint`.
Re-fetching by URL avoids that account entirely, at the cost of a fetch that is cheap and already necessary.

This decision does not cover the `communication`-to-`identity` module edge inversion slice 5 of the same design needs so the expiry-warning producer can live in `identity`.
That inversion changes a module boundary `ApplicationModules.verify()` enforces and earns its own ADR when slice 5 lands, not this one.

## Consequences

- No certificate rotation sweep exists in axonia for SAML, and none should be added; a reader who finds `metadataDescriptorUrl` set and no sweep now has this record to explain why.
- Axonia's daily watch on a SAML connection is a health signal, not the rotation mechanism: it stamps `metadata_checked_at` on every attempt whose descriptor URL has not since changed, and `metadata_reachable` and `metadata_confirmed_at` from the outcome, and it never writes or clears a certificate.
- The Entra SAML shape derives its metadata URL server side from the directory id and the application id; a caller cannot make Keycloak fetch an administrator-typed Entra URL, closing off a class of request forgery through Keycloak's outbound fetch rather than mitigating it.
- A generic SAML connection's metadata URL passes through the same write-path check, `PublicHttpsUrl.require`, as an OIDC connection's issuer, so "what counts as private" has one answer across both, the answer that matters for the outbound fetches which depend on it: axonia's own, and Keycloak's.
- `ClaimUrlPhotoSource` re-implements that same question for a third kind of outbound fetch, behind an operator-configured host allowlist that is the load-bearing control on that path; its own inlined check is missing the IPv6 unique-local case, a real but secondary gap rather than a load-bearing one, and it is recorded here so an auditor can rank the three fetches correctly rather than being alarmed about the wrong one.
- `sso_connection` still holds no raw SAML metadata document, so the personal-data footprint declared for it stays accurate without a special case for this feature.

## Trade-offs

- The write-path check's residual limits are accepted, not closed: a host that resolves differently between the write-time check and Keycloak's later fetch is not caught (the general DNS rebinding shape), the CGNAT range slips for want of a JDK predicate, and a leading-zero octal IPv4 literal slips because the JDK's resolver parses it into a different, genuinely public address rather than because any predicate misjudges it.
  This decision does not raise the bar for a SAML metadata URL above what an OIDC issuer already accepts through the same code.
- The app-scoped Entra document is kept although a 2026-09-07 measurement showed the tenant-wide document is a superset for an application using an Entra-minted certificate.
  The customer-uploaded-certificate case that would settle it remains untested, and the choice costs one field on the Entra tile rather than a behaviour.
  If it turns out the tenant-wide document always suffices, the derived URL can be simplified to take the directory id alone; nothing about this decision depends on the prediction being right, because a wrong prediction degrades to a working connection on stale certificates rather than a broken one.
- Keycloak's own refresh interval for descriptor-URL certificates was not measured, so how quickly a customer's rolled certificate becomes effective in axonia's broker is presently unknown, bounded only by Keycloak's own cache and its "Reload keys" action.

## Amendments

- **Amended 2026-12-30, the residual limits of the address check.**
  Two of the limits recorded above no longer hold.
  `PublicAddresses`, now shared by every module, refuses the carrier-grade NAT range `100.64.0.0/10`, and refuses an IPv4 literal in any form but plain dotted decimal, whatever it resolves to.
  `ClaimUrlPhotoSource` asks it as well, so there is one answer to what counts as private, IPv6 unique local addresses included.
  It refuses every IPv6 address outside `2000::/3`, the ranges inside it that can lead to a private IPv4 address (6to4, Teredo), and a NAT64 address that carries one.
  What remains is the general one: a host that resolves differently between the check and a later fetch is not caught.

# ADR-0039: A Microsoft-issued domain is proved by the directory that issued it

- **Status:** Accepted
- **Date:** 2026-09-06
- **Scope:** Repository-wide (the `identity` bounded context)
- **Roadmap:** [[docs/roadmap/0075-never-checked-and-never-reached.md]]
- **References:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]], [[docs/adr/0036-the-edge-is-the-oauth-client.md]]

## Decision

axonia accepts two proofs that an Organization owns an email domain, and the second one is deliberately narrow.

**DNS TXT stays the sole proof of every real domain.**
Nothing below widens it.

**A domain under `onmicrosoft.com` may instead be proved by the Microsoft directory that issued it.**
A domain `D` verifies for Organization `O` without DNS if and only if `D` sits under `.onmicrosoft.com` and both of these hold:

1. `O` holds a connection `C` whose provider federates a Microsoft directory (`ENTRA` today), with `protocol = OIDC` and `tenantProvedAt != null`.
   The rule asks `IdpProvider.federatesMicrosoftDirectory()` rather than naming a vendor, so the next vendor with a directory is a catalogue entry rather than a search through every branch that happened to say Entra.
   That stamp means Microsoft authenticated somebody at `C.aadTenantId` **through `C`**, read from the `identity_provider` and `entra_tid` claims of a verified sign-in token.
2. Microsoft's discovery for `D` resolves to `C.aadTenantId`, taken from the `issuer` field of `GET https://login.microsoftonline.com/{D}/v2.0/.well-known/openid-configuration`.
   A `400` means not vouched.

The rule lives in `DirectoryDomainProof`, whose class javadoc is its authoritative in-code statement.
The suffix test runs before the lookup, so the refusal of every real domain is independent of whatever Microsoft answers.
`MICROSOFT_ISSUED_SUFFIX` carries its leading dot so the test is a label boundary rather than a string ending, and a length test refuses the apex `onmicrosoft.com` itself.

**The claim records which proof made it.**
`sso_email_domain_claim` carries `proof_method` (`DNS_TXT` or `MICROSOFT_DIRECTORY`) and, for the second, `vouched_by_connection_id`.

**A vouched proof dies with the stamp that vouched for it.**
`EmailDomainClaims.revokeVouchedBy` un-verifies every domain a connection vouched for, and is called wherever that connection's tenant stamp stops standing: `EntraTenantProof.provedAtAfter` clearing it on a repoint, and the connection being deleted.
A DNS-proved domain is untouched, because `EmailDomainProof` records no voucher on that path at all.

## Context

An Organization whose only domain is `*.onmicrosoft.com` could never sign in.
Routing is `declared ∩ verified`, verification was a DNS TXT record, and Microsoft operates the `onmicrosoft.com` zone and delegates no part of a tenant's subdomain of it.
`_axonia-verification.<tenant>.onmicrosoft.com` is unpublishable by construction.
That was measured against Microsoft's public endpoints before this design was written, not assumed: the same probe run confirmed that Microsoft's discovery endpoint answers `200` with an `issuer` naming the tenant for a real name and `400` for a fabricated one, so the lookup has discriminating power rather than merely returning something.
That refusal carries `error = invalid_tenant` alongside `AADSTS90002 Tenant not found`, which are two spellings of one response: `MicrosoftDiscoveryTenantDirectory` records the `AADSTS` code, and the OAuth `error` field is what its test stubs.

The dead end is what this decision exists to close, and it is the whole of what it exists to close.

**Neither half of the rule is sufficient alone, and the reason is not symmetric.**

Condition 2 alone is a squat vector.
A tenant id is published in a discovery document any caller can fetch, so an administrator holding `sso:write` in one Organization could type Microsoft's own and claim `microsoft.com`.
`EmailDomainClaims` exists to stop exactly that, and the harm is not only routing another company's mail domain: claiming a domain first also locks its real owner out of onboarding, because Keycloak refuses one domain in two Organizations.

Condition 1 alone says nothing whatever about `D`.

### The pair is weaker than the DNS check beside it, not stronger

An earlier draft of the design claimed the two conditions together were "strictly stronger than the DNS check they stand beside", on the reasoning that Microsoft binds a custom domain to a tenant only after running its own DNS verification.
**That claim was false.**
It was retracted during slice 1, on 2026-09-05, after adversarial review, and the narrowing to `*.onmicrosoft.com` is the correction rather than a cautious choice made on top of a sound rule.

Publishing a TXT record requires control of the domain's DNS zone, which is an administrative capability a handful of people hold.
The tenant stamp requires only the ability to **authenticate at the tenant**, which every employee has and which a B2B guest may have.
So on custom domains the pair is markedly weaker than DNS.

The worked example is what makes the asymmetry undeniable.
An ordinary Contoso employee registers a multi-tenant app in a tenant of their own.
They point an axonia connection in their own Organization at Contoso's tenant `T` with those client credentials, which satisfies `EntraTenantGuard`: the issuer host is Microsoft's and `aadTenantId` is the first path segment of it.
They consent for themselves, sign in, and Keycloak's `entra-tid-importer` delivers `tid = T`.
`tenantProvedAt` is stamped.
Microsoft's discovery for `contoso.com` resolves to `T`, so condition 2 holds honestly, and had the rule accepted custom domains the employee would have verified `contoso.com` in their own Organization, locking the real Contoso out of onboarding for precisely the reason `EmailDomainClaims` exists.
Microsoft confirming that it maps `contoso.com` to that directory does not close the gap: it confirms the directory, and the attacker has already authenticated at the directory.

The residual risk `EntraTenantProof` accepted for *reading* a group directory is not the same risk as *permanently claiming* a namespace.
Graph reads fail soft and are revocable; a domain claim is exclusive across Organizations and denies a stranger their onboarding.

### Why `*.onmicrosoft.com` costs nothing the design wanted

Those are the names Microsoft issues and operates itself.
No TXT record can ever exist for them, which is the entire dead end.
Confining the second proof there therefore gives up nothing: every domain that could be proved by DNS still is, and the only domains admitted are the ones DNS can never reach.
What remains is an insider claiming their own employer's tenant subdomain, a name nobody routes mail on.

`DirectoryDomainProofTest.refusesACustomDomainMicrosoftGenuinelyMapsToTheProvedDirectory` holds that boundary directly, because the two halves read as though they compose into something strong and they do not.
Widening the suffix rule back out is the mistake to guard against, and that test goes red on any relaxation of it.

### The alternative rejected

Requiring the proving sign-in's own address to sit at the domain being claimed.
It is a stronger general rule, and it closes nothing here.
Nobody holds an address at `contoso.onmicrosoft.com`, so it would have left the dead end exactly as shut as it was.

### Why the lifetime coupling is mandatory rather than bookkeeping

`EntraTenantProof.provedAtAfter` already clears the tenant stamp whenever a connection is repointed at a different directory, on the stated rule that proving ownership of one directory can never be spent on reading another.
A vouched domain has to fall with it.
Without that, an administrator proves a domain against their own directory, repoints the connection at somebody else's, and the domain keeps a verification that now rests on nothing.
That is the laundering the stamp's own expiry exists to refuse, arriving one step later.

`vouched_by_connection_id` deliberately carries no foreign key, because no `ON DELETE` action expresses the rule.
`SET NULL` would leave the domain verified with no voucher at all, which is the laundering itself.
`CASCADE` would destroy the Organization's claim on the domain outright, token and published record included, as a side effect of deleting a connection, when what a delete costs is the proof and never the claim.

## Consequences

- **The dead end is closed.**
  An Organization whose only domain is `<tenant>.onmicrosoft.com` completes a brokered sign-in test over `kc_idp_hint`, which needs no routing at all, and then verifies that domain in one action with no DNS record ever needed.
- **The proof is Organization-level, not connection-level.**
  `POST /sso/email-domains/{domain}/verify-via-directory` sits on `EmailDomainClaimController` beside the DNS `verify`, and any proved Entra OIDC connection in the Organization whose tenant Microsoft names may vouch.
  Hanging it off a connection would have implied the proof belongs to that connection, which is the coupling the revocation rule then has to undo by hand.
- **A domain Microsoft does not place in a proved directory is an ordinary "not yet", never an error.**
  An administrator who has not yet run the sign-in test is in a normal state, not a broken one.
- **`EntraTenantGuard`'s Microsoft host pin is now load-bearing twice.**
  It already decided whether Graph could be read; it now also decides whether a namespace can be claimed.
  Relaxing the host allowlist lets an administrator point the issuer at an OpenID provider they run, which emits whatever `tid` they ask for, and every proof downstream confirms them against themselves.
  Widening `EntraTenantBinding`'s host set, to a sovereign cloud for instance, has to reckon with domain ownership and not only with which Graph base URL tokens are minted against.
- **The outbound lookup is rate limited** the way `EmailDomainVerificationRateLimiter` limits DNS, since it is another administrator-triggered outbound call.
  The suffix test running first also stops a claim becoming an unbounded supply of fetches against arbitrary names.
- **`sso_email_domain_claim` gained columns rather than a new table**, so ADR-0017's registration points are untouched.

## Trade-offs

- **An insider can claim their own employer's tenant subdomain.**
  This is the residual risk the narrowing leaves, stated rather than smoothed over.
  An employee of Contoso can prove `contoso.onmicrosoft.com` in an Organization of their own and lock Contoso out of using that name.
  It is accepted because nobody routes mail on an initial tenant name, because the alternative is leaving the dead end open, and because the harm is bounded to a single Microsoft-issued label rather than a company's real domain.
- **A SAML customer keeps the DNS path only, so the dead end stays open for them.**
  `EntraTenantProof` refuses SAML connections for a stated trust-root reason: the signing certificate comes from the administrator's own paste, so a `tenantid` riding on an assertion validated against that key is another self-assertion wearing the shape of one that is not.
  An Entra SAML customer whose only domain is `*.onmicrosoft.com` therefore still cannot sign in.
  Closing that means giving SAML a trust root the customer does not choose, by fetching Entra's federation metadata from Microsoft over HTTPS rather than accepting a paste.
  That is a change to how SAML connections are configured rather than to how they are proved, and it belongs in its own item.
- **The rule depends on an external endpoint's answer.**
  Microsoft's discovery going down means new `*.onmicrosoft.com` domains cannot be proved until it returns.
  Already-proved domains are unaffected, and the failure is a "not yet" rather than a revocation.
- **Two proof methods are two code paths that can drift.**
  They are held together by `proof_method` being recorded on every verification and by the revocation rule reading it, rather than by convention.
  The adversarial tests are the ones that matter here: a domain must not verify when Microsoft vouches but the tenant is unproved, and must not verify when the tenant is proved but Microsoft names a different one.
  A green happy path proves nothing about either.

# ADR-0042: An Entra SAML connection proves its directory on Microsoft's keys

- **Status:** Accepted
- **Date:** 2026-09-09
- **Scope:** Repository-wide (the `identity` bounded context)
- **Amends:** [[docs/adr/0039-a-microsoft-issued-domain-is-proved-by-the-directory-that-issued-it.md]]
- **References:** [[docs/adr/0040-keycloak-fetches-saml-metadata-and-axonia-derives-the-url.md]]

## Decision

**A sign-in through an Entra connection proves the Microsoft directory that connection names when the assertion carrying the directory id was validated against keys that are Microsoft's, whichever protocol carried it.**
Over OIDC that has always been true, because the keys come from the discovery document at an issuer `EntraTenantGuard` pins to a Microsoft host.
Over SAML it is true of exactly one of the two trust roots a connection can rest on: the one where Keycloak downloads its validating certificates from the federation-metadata address axonia derives from the directory id and the application id.
A SAML connection resting on a certificate an administrator pasted is refused, and so is one whose trust root was never recorded.

`EntraTenantProof.expectsATenantProof` is that rule, and it gains no second spelling on the side that decides.
The console carries a deliberate mirror of it, `restsOnMicrosoftsKeys`, so it never offers an action the backend will refuse, and that one mirror is what every console rule reads rather than each restating the test.
`isProvedBy`, `graphReadsAllowed`, `DirectoryDomainProof.voucherFor` and `ConnectionTestVerdict` all read it, so "should this connection have proved a directory?", "did it?", "may it vouch for a name?" and "may its directory be read?" can never answer over different populations.
`graphReadsAllowed` re-asks it on the read path, so a stamp on a row that has since fallen back to a pasted certificate reads no directory.

**The trust root is a fact recorded at the hand-over, not inferred afterwards.**
`sso_connection.saml_trust_root` holds `DESCRIPTOR_URL` or `PASTED_CERTIFICATE` for a brokered SAML connection, and null otherwise.
It is computed by `SsoProviderConfigMapper.trustRootOf` from exactly the input `validatingKeysOf` reads, and written by the same save that hands Keycloak the configuration, so the row records what Keycloak was actually given rather than what somebody intended it to be given.
A DRAFT save writes null, because it hands Keycloak nothing and therefore changes no keys, so the row stops claiming a root rather than asserting one this write did not put there.
It is never derived from `metadata_confirmed_at`.

**A proof does not survive its trust root.**
`EntraTenantProof.provedAtAfter` takes the root the write is about to record beside the tenant, and drops the stamp when the write puts a SAML row on a pasted certificate, exactly as it already drops it when the connection is repointed at another directory.
The domains that stamp vouched for fall with it, through the revocation path ADR-0039 already defined.
A DRAFT save carries no root, hands Keycloak nothing, and therefore changes no keys: it leaves the stamp for the next ENABLED save to judge, while the read path refuses that stamp meanwhile because the stored root is not `DESCRIPTOR_URL`.

**The importer is provisioned on every Entra SAML connection, and the gate lives in `EntraTenantProof` alone.**
`KeycloakBrokerMappers.entraSamlMappers` reconciles `entra-tid-importer`, reading `http://schemas.microsoft.com/identity/claims/tenantid` into the `entra_tid` user attribute, on every Entra SAML connection regardless of its trust root.
Which connections may be proved is decided by the rule above and by nothing about which mappers happen to be installed.

**`verify` asserts that the row and Keycloak agree.**
A row saying `DESCRIPTOR_URL` beside a Keycloak holding a pasted certificate, or the reverse, reads UNHEALTHY and names the disagreement.
On the descriptor root both halves of the claim are compared, the flag and the address: a Keycloak fetching diligently from an address the row does not name validates against whoever publishes that document, which is the one thing the descriptor root exists to rule out.

**Existing Entra SAML connections earn the proof by being saved once, where a save can reach Microsoft's keys.**
There is no backfill and no migration of the stamp.
A null trust root reads as "not on the descriptor root", the importer arrives with the next credentialed save, and the console's Directory access section says so.
A connection that carries no application id has no descriptor address to derive, so a save records a pasted certificate and the console says the application id is what is missing; the console cannot add one to an existing connection today, which the product doc records as a known limitation.

### What this amends in ADR-0039

ADR-0039's condition 1 required `protocol = OIDC`; the requirement is now that the connection rests on Microsoft's keys, which admits an Entra SAML connection on the descriptor root and continues to refuse every other SAML connection.
Its trade-off "A SAML customer keeps the DNS path only, so the dead end stays open for them" no longer holds for a connection on the descriptor root.
That trade-off expected the configuration change alone to close it - giving SAML a trust root the customer does not choose - and called that "a change to how SAML connections are configured rather than to how they are proved".
The configuration change shipped as ADR-0040 and did not close it: the proof path still refused SAML outright and imported no directory id to judge, so how a connection is proved had to change as well, which is what this decision does.
Everything else in ADR-0039 stands unchanged: DNS TXT remains the sole proof of every real domain, the directory-vouched proof stays confined to `*.onmicrosoft.com`, both halves of it are still required, and a vouched domain still dies with the stamp that vouched for it.

## Context

An Entra connection reads its customer's directory, for group discovery and corporate avatars, only once `tenant_proved_at` is stamped.
The stamp is the one fact about a named directory that an administrator cannot simply assert: that Microsoft authenticated somebody at it, through this connection.
Until now only an OIDC connection could earn it, so an Entra SAML customer kept SCIM-only groups, initials-only avatars, and no way at all to prove a name Microsoft issued.

That refusal was right when it was written, and its reason had gone stale.
The reason was never the protocol: it was the trust root.
A SAML connection validated its assertions against a certificate the administrator pasted, and an attacker who pastes metadata naming the victim's entity id alongside a certificate they generated can sign an assertion carrying any tenant id they like.
A proof on that root is a self-assertion wearing the shape of one that is not, which is the exploit ADR-0039 exists to refuse.

ADR-0040 gave the Entra SAML path a trust root the customer does not choose.
Keycloak now validates against certificates it downloads itself from a federation-metadata address axonia derives from the directory id and the application id, and refuses one supplied in the request body, which is the same footing the OIDC discovery document stands on.
A SAML assertion validated against Microsoft's downloaded certificates is Microsoft's word to exactly the degree an OIDC token validated against Microsoft's discovery keys is, so the protocol distinction had become a proxy for a distinction that no longer tracked it.
What remained was mechanical: an importer, a proof rule that accepts what it imports, and a record of which root a given connection actually rests on, so the refusal keeps standing wherever every word of the old objection still holds.

Entra puts `http://schemas.microsoft.com/identity/claims/tenantid` on every SAML assertion by default, per Microsoft's own SAML token reference, and the `entra_tid` user-profile attribute and its client protocol mapper were already deployed in the realm and are protocol-agnostic.
So no realm change was needed, and the closing note in `configure-entra-tid.sh` that declared SAML permanently out of scope is the only operator-facing artefact that had to be rewritten.

### Why the trust root is stored rather than inferred

`metadata_confirmed_at` looks like the same fact and is not.
The daily sweep stamps it without touching Keycloak, so an ENABLED connection whose first fetch failed keeps a pasted certificate in Keycloak while the row later reports the address confirmed.
Granting the proof off that column would grant it on a key the administrator chose, which is precisely the exploit being refused, arriving through a column nobody would think to read as a security control.
Recording the root at the save that hands Keycloak its configuration, from the same input the configuration itself is built from, means the two cannot disagree at the moment they are written, and `verify` is what watches for drift afterwards.

**Rejected: reading Keycloak's identity-provider config at proof time.**
It is the most direct answer, and it puts an Admin API call on the first request of every sign-in window, for every unproved connection, forever.
The proof question is asked on a just-in-time provisioning path that has to stay cheap, and a network call there fails in a way that reads as an unproved directory rather than as an outage.

**Rejected: a backfill from the freshness columns.**
Same fault as inferring, applied retroactively and invisibly, to rows nobody would re-examine.
A save is a cheap, deliberate, administrator-visible act, and it is the precedent `configure-entra-tid.sh` already set for the OIDC importer.

### Why the importer is unconditional

Reconciliation is additive and never removes a mapper, so a connection that fell back to the pasted root would keep an importer installed under its previous root regardless.
A gate that read "is the importer installed?" would therefore be wrong for that connection, and would in any case be defeatable by an operator adding a mapper by hand in the Keycloak console.
Keeping the mapper set a pure function of protocol and provider is also what keeps a connection's sibling aliases identical and what lets `verify` compare a broker against a specification at all.

**Rejected: widening the intended mapper set to take the trust root**, which would make the provisioned mappers lag the row between saves and give `verify` two moving parts to compare instead of one.

The importer's sync mode is FORCE, so an assertion arriving without the claim clears the attribute rather than leaving a stale value behind.
For a tenant id that is the correct outcome: the value is only ever meaningful as the directory this very sign-in came from.

## Consequences

- An Entra SAML customer whose connection rests on the derived metadata address gets what an OIDC customer gets: directory group discovery, corporate avatars, the consent check, and the ability to prove a `*.onmicrosoft.com` name that no DNS record could ever reach.
  The dead end ADR-0039 closed for OIDC customers is now closed for them too.
- A SAML connection resting on a pasted certificate is refused for a reason the console can state, and states: it is not waiting for a sign-in, it is waiting for a different trust root, and saving the connection again is what moves one that carries an application registration.
- `saml_trust_root` is a claim about another system's state, so `verify` gained the job of checking it; it is the one place that reads both the row and Keycloak.
- The proof rule has one implementation with four callers, so widening or narrowing which connections may prove a directory is a single edit, and the domain proof cannot drift away from the Graph read.
- The realm is untouched, and the operator script that configures the shared halves now says what an Entra SAML connection needs rather than declaring it permanently out of scope.
- An Entra SAML connection saved before the trust root existed reads as unproved and is refused, until somebody opens it and saves it once.

## Trade-offs

- **The gate reads a row rather than the system the row describes.**
  Between the save that records the root and the next `verify`, an operator with access to the Keycloak console can put a pasted certificate under a connection whose row still says `DESCRIPTOR_URL`, or repoint that connection at a metadata address of their own, and the proof would stand on it.
  That window is the price of not making an Admin API call on the sign-in path, and it is watched rather than closed: `verify` compares the flag and the descriptor address and reports the disagreement in both directions, and no build gate can see it, because the fact lives in a running Keycloak.
- **ADR-0039's residual insider risk now applies to a larger population.**
  An employee who can authenticate at their employer's directory could already claim that employer's `*.onmicrosoft.com` name in an Organization of their own through an OIDC connection; they can now do it through a SAML connection on the descriptor root as well.
  The harm is unchanged and is the one ADR-0039 accepted: a single Microsoft-issued label nobody routes mail on.
- **The importer runs on connections whose value is deliberately ignored.**
  An attribute imported and then refused costs nothing at runtime, but a reader who finds `entra_tid` populated on a pasted-root connection may take its presence for a proof.
  The rule is stated in `EntraTenantProof`'s own javadoc, which is the only place it is enforced, rather than being visible from the mappers.
- **Whatever ADR-0040 left open about the derived address is inherited here.**
  Keycloak's own refresh interval for descriptor-URL certificates is still unmeasured, so how quickly a rolled Microsoft certificate becomes effective is bounded only by Keycloak's cache, and a proof now rests on that path as well as a sign-in.
- **Nothing repairs an existing connection automatically.**
  An administrator who never opens their Entra SAML connection again never gains the capability, and the only signal they get is the console section that tells them so.

# Roadmap: The credential nobody renewed

- **Status:** Shipped
- **Stakeholders:** Customer IT admin (primary, the one who holds the credential and is the only person who can renew it) · Member (secondary, the one locked out on the day it lapses) · axonia operator (secondary, the one who takes the call)
- **Theme:** Enterprise integration
- **Date:** 2026-09-06
- **Follows:** [[docs/roadmap/0075-never-checked-and-never-reached.md]], whose "Known open edges" names the SAML metadata fetch as belonging in its own item

## Problem / Opportunity

Every SSO connection axonia brokers rests on a credential that expires, and axonia records nothing about when.
No column holds an expiry date, no sweep watches one, and nothing tells an administrator that the connection they configured two years ago is about to stop working.

The failure has no warning and no partial form.
On the morning the credential lapses, every person in that customer's organization is locked out at the same moment.
The console still reports the connection healthy, because `issuer_reachable` asks whether the provider answers and the provider answers perfectly well - it is the credential that is dead, and nothing looks at it.
The first signal axonia gets is a support ticket from a customer whose whole company cannot sign in.

The two protocols fail on different clocks, and only one of them can be rescued without a human.

## What was measured

Measured on 2026-09-06 against a live Entra directory, on the app registration `axonia-local`.

- The OIDC **client secret** is capped by the tenant's own policy at **720 days**.
  Microsoft's portal maximum is 24 months, and a tenant may cap it lower.
- The SAML **token signing certificate** on the same app registration expires **20/07/2029**, three years out, and Entra publishes an App Federation Metadata Url that serves its replacement automatically.
- The two are not independent.
  Configuring SAML sign-on mints the token signing certificate, and Entra then signs that application's **OIDC** tokens with it too: the `kid` Keycloak could not resolve, `8fFQ6Cx7oozOOXcd3HP33iczL_Q`, base64url-decodes to `F1F150E82C7BA28CCE39771DDC73F7DE27332FF4`, the certificate's own thumbprint.
  That defect is fixed (`MicrosoftAppDiscovery`), but it is the reason this item exists: the certificate's lifecycle already reaches into the OIDC path.

What the codebase holds today, confirmed by reading it:

- `SsoConnectionEntity` persists `oidc_issuer` and `saml_sso_url` and nothing else about the credential.
  No expiry, no metadata URL, no certificate.
- The SAML signing certificate lives only in Keycloak's identity provider config.
  `V89__sso_connection_issuer_and_callback.sql` records the deliberate decision not to store the raw metadata XML, because a descriptor may carry `<ContactPerson>` naming a real person and that would make the table personal data.
  **That decision stands and this item must not overturn it.**
- Nothing re-fetches SAML metadata after the first save.
  `grep @Scheduled` across `dev.axonia.identity` returns nothing; no sweep touches SSO connections at all.
- `ConnectionIssuerCheck` asks nothing of the network for SAML, by design: the presence of `saml_sso_url` is the record that metadata was handed over.
- There is **no path to email an organization's administrators**.
  `OutboundMessage` carries `recipientUserIds` and every producer resolves its own recipients; the four existing message types address community members, attendees, a facilitator, or the whole enterprise directory.
  No role-scoped recipient resolver exists.

## The asymmetry that decides the shape

| | what expires | typical life | can axonia renew it with no human? |
|---|---|---|---|
| **SAML** | the identity provider's token signing certificate | 3 years | **Yes.** Entra publishes a federation metadata URL and generates the successor certificate ahead of expiry. Fetching that URL on a schedule picks it up silently. |
| **OIDC** | the client secret | ≤ 720 days here | **No, and never.** Only a tenant administrator can mint a secret. There is no API, no delegation, no automation that obtains one. |

This inverts the intuition that OIDC is the more modern and therefore lower-maintenance choice.
OIDC rotates its **signing keys** automatically, which is real and is what `MicrosoftAppDiscovery` now depends on, but that is a different key from the client credential.
On the credential itself, SAML is renewable without anybody and OIDC is not.

So the plan is not "make OIDC better".
It is: make the renewable one actually renew, make the un-renewable one visible far enough ahead that a human can act, and let a customer choose between them knowing which is which.

## What to build

Six slices, ordered so each one is worth shipping alone.

### Slice 1 - say which protocol a connection speaks

The smallest and the most overdue.
`providerLabel` renders "Microsoft Entra ID" and swallows the protocol; the connection detail page never states it anywhere.
An administrator therefore cannot tell which of two very different configuration paths they are on, and this cost real time on 2026-09-06: an Entra administrator looking for the OIDC settings landed on **Enterprise applications → Single sign-on**, which offers only SAML, Password-based and Linked, and concluded axonia was missing a field.

- Show the protocol beside the provider on the connection detail header.
- On the Connect step, name where in the provider's own console the value belongs.
  For Entra over OIDC that is **App registrations → Authentication**, not the Single sign-on blade.
  For Entra over SAML it is **Enterprise applications → Single sign-on**.
- Copy rules apply: no we/us/our, no you/your, no em dash, and the guards in `copy-voice.test.ts` enforce them.

Frontend only. No migration, no API change.

### Slice 2 - fetch SAML metadata instead of accepting a paste

The load-bearing slice. It closes 0075's open edge and delivers certificate rotation in the same stroke.

- Store the **federation metadata URL** on the connection row.
  Store the parsed `entityId`, `ssoUrl` and a certificate fingerprint for change detection.
  **Never store the document**, per V89's privacy decision - refetching is what makes storing it unnecessary.
- Fetch it on save, and keep the paste as the fallback for a provider that publishes no URL.
- The URL is customer-chosen, so the fetch carries exactly the constraints `HttpOpenIdDiscovery` already carries, and must **reuse** them rather than restate them: absolute `https`, no userinfo, every resolved address checked against `PublicAddresses`, redirects refused by the `ssoDiscoveryRestClient` transport, body bounded.
  A second implementation of these rules is the failure mode to avoid; `HttpOpenIdDiscovery`'s own javadoc already warns that the guard and the write-path shape check must not drift apart.
- A per-organization sweep refetches on a schedule and rewrites Keycloak's `signingCertificate` when the fingerprint changes.
  ADR-0027 shape: narrow discovery read via `OrganizationIds`, `OrganizationScope.runAs` wrapping a separate `@Transactional` unit bean, per-organization `try/catch` so one tenant cannot abort the tick.
  `@ConditionalOnProperty(matchIfMissing = true)`, disabled in `application-DEV.properties`, wrapped in `heartbeat.record(...)` with a new constant on `SweepHeartbeat.Sweep` - that enum is a closed list and adding to it is part of the slice.
  Test it with the established four: disabled-in-tests, enabled, condition-guard, and schedule-intervals, with behaviour tested on the unit rather than the tick.
- Entra rolls the certificate ahead of expiry, so a daily refetch is ample.
  A metadata URL that stops answering must not clear a working certificate - fail closed on the write, and record the failure for slice 5.

### Slice 3 - offer Entra over SAML

The backend **already accepts** `provider = ENTRA, protocol = SAML`: `CreateSsoConnectionRequest` places no cross-field constraint, `OidcIssuerSource` returns early for non-OIDC, `EntraTenantGuard.loginTargets` has an explicit SAML arm binding the tenant to the entity id and SSO URL, and `KeycloakBrokerMappers` has a first-class `entraSamlMappers()` branch.
What is missing is a catalogue tile - `PROVIDER_CATALOGUE` holds exactly three entries and none pairs Entra with SAML.

- Add the fourth tile.
  `ConnectionCataloguePicker`'s stated principle is that the protocol is a consequence of the provider rather than a second question, and that principle survives: this is two Entra tiles distinguished by what the customer's directory offers, not a protocol toggle bolted on.
- **Carry the honest caveat.** `KeycloakBrokerMappers` adds the `tid` mapper for Entra OIDC only, because a SAML assertion's tenant id is the administrator's own claim and `EntraTenantProof` refuses it.
  So Entra over SAML cannot prove a tenant today, and `*.onmicrosoft.com` domain proof is unavailable on it.
  Slice 2 is what changes that: a certificate fetched from Microsoft over HTTPS is not an administrator's claim, and it is the basis on which SAML could earn tenant proof.
  Sequence 3 after 2, and say plainly in the console which capability the choice costs until it does.

### Slice 4 - make the OIDC credential panel tell the truth

Today both fields start empty on every visit, because neither is readable: the credential is write-only and the scopes live in Keycloak.
That is honest but it makes the single most common edit - rotating the secret - demand that the client id be retyped alongside it.

- **Persist the client id and show it.** It is not a secret: it rides in every authorization URL and is on Entra's overview blade.
- **Keep the secret write-only.** Do not render a masked placeholder.
  Keycloak's own `**********` is the cautionary tale: it reads as data, and only the write path knows it is a sentinel to swap back.
- Replace the empty box with state: **"Set, expires 12 March 2027"** or **"Not set"**, and a field that means *replace* when filled and *leave alone* when empty.
- Record the expiry the administrator states on save.
  Entra shows the date at the moment the secret is created.
  One date field, no Graph permission, and it works for Okta and generic OIDC too.

### Slice 5 - watch it, and warn

A date nobody sees is worth nothing, and this slice is the point of slice 4.

- A per-organization sweep - the same ADR-0027 shape as slice 2, and plausibly the same tick - flags a connection whose credential expires within 30 days, and one whose fetch has been failing.
- The console shows it on the connection and on the connections list.
- **Email the organization's administrators.** This is the prerequisite with real cost: no role-scoped recipient resolver exists, so this slice builds one, plus a `MessageType`, a `.html` and `.txt` template pair under `templates/mail/`, and the `ChatPostMatchesMailTest` parity assertion.
- Like `SESSION_AWAITING_CLOSE`, this is load-bearing rather than a courtesy: `MessageSubjectPolicyAdapter` should not let it be opted out of.
- Fire at 30 days and again at 7, then stop.

### Slice 6 - make an expired credential legible

Reactive, cheap, and correct even when every slice above was skipped or ignored.

- Entra answers an expired secret with `invalid_client` / `AADSTS7000222`.
  Surface "the client secret has expired" rather than a generic broker error, on the connection and in the sign-in test.
- Same class of fix as the one shipped on 2026-09-06, where the real cause hid behind "Unexpected error when authenticating with identity provider" until the Keycloak log was read by hand.

## Explicitly not doing

- **Reading the expiry from Microsoft Graph.**
  `passwordCredentials[].endDateTime` would be authoritative and need no human to type a date, but reaching it requires `Application.Read.All`, which reads **every** app registration in the tenant.
  That is a large consent ask for one date, customers will refuse it, and per ADR-0014 the `Axonia-Graph` app deliberately holds only `GroupMember.Read.All` and `ProfilePhoto.Read.All`.
  A stated date that is occasionally stale beats a consent screen that is declined.
- **`private_key_jwt` client authentication.**
  It is the only design that removes the OIDC expiry rather than managing it: axonia holds the key pair, the customer uploads a public certificate once, and axonia controls its own rotation.
  Keycloak's OIDC broker supports it.
  Out of scope here because it changes what a customer configures at all, and it deserves its own item once slices 1-6 have shown how often the secret actually lapses.

## Open questions, answered

The four questions this item opened were all closed during design and implementation, and two of them were answered by being falsified rather than decided.
A fifth answer is recorded here because it overturned a slice this item specified.

- **Should an expiry warning bypass the communications kill switch? No, and the gap it leaves is closed on axonia's side instead.**
  Nothing in the product bypasses that switch, and an organization may have silenced its own mail for a reason axonia cannot see, so this did not become the first exception.
  What the argument for bypassing was really worried about is a customer nobody warns, and that is answered by telling the operator rather than by overriding the customer: the back office carries a cross-customer view of every connection whose credential is expiring or already lapsed.
  A tenant that has turned email off still sees the in-app entry and the state on the connection itself.

- **Does the expiry date belong to the connection or to the credential? To the connection, as one of three answers rather than as a nullable date.**
  A bare date field would have made administrators invent one, because Okta and Keycloak-as-an-identity-provider both issue secrets that genuinely never expire.
  So the column states which of three things is true - a date, an explicit "does not expire", or that nothing was recorded - and the database enforces that a row holding a date says so and a row saying so holds one.
  Replacing the secret without restating the choice clears it, which is the honest behaviour the question asked for.
  The part of the answer that did not survive contact is the claim that the "not recorded" population can only shrink: the console form requires the choice, but the API that owns the field accepts a request that replaces a secret and says nothing about its lifetime, because saying nothing is a true answer and refusing it would make the column's own third state unwritable.
  So that population shrinks through the console and can still grow through the API.

- **Which clock does the SAML refetch trust? None, because axonia does not refetch certificates at all.**
  This question assumed a rollover window in which the metadata document serves an old certificate and a new one, and it assumed axonia would have to choose between them.
  Both assumptions were wrong.
  Measured against a live directory, the document carries between three and fifteen signing certificates at rest, all the time, so taking the first was wrong in the steady state rather than only during a rollover.
  And the identity provider axonia operates already downloads and caches every certificate from a metadata address and refreshes them on its own schedule, which made the sweep this item budgeted a second implementation of a feature that was already there.
  So axonia stores the address, derives it for Entra from the directory and application the connection already names, and hands it over.
  It parses the document once at save for the two facts the identity provider does not take from that address, and it writes no certificate and clears none, ever.

- **What happens to a connection whose metadata URL has been failing for a week? Nothing is cleared, and the console says how stale the last confirmation is.**
  A working connection keeps working: the certificates already cached go on validating sign-ins whether or not the address answers.
  Two separate stamps make that legible, because one cannot answer both questions at once - the first failure would overwrite the last success and the console would lose the only number worth showing.
  One moves on every attempt, so a sweep that has silently stopped is visible; the other moves only on success, so "last confirmed six days ago" is answerable.
  Reachability is a three-state fact for the same reason issuer reachability is: never asked and asked-and-refused are different, and a dead scheduler must stay distinguishable from a dead customer address.

- **A fifth answer, which falsified this item's sixth slice.**
  Slice 6 was specified as naming the provider error a lapsed client secret produces and surfacing it as a sign-in-test reason code, on the strength of Entra answering `invalid_client` and `AADSTS7000222`.
  Measured against the identity provider axonia runs, nothing of that reaches axonia, and neither would anything else.
  A brokered sign-in refused for a bad client credential ends on the identity provider's own error page - the same "Unexpected error when authenticating with identity provider" this item set out to replace - and never returns to axonia at all, so no verdict is recorded and the reason code would have been dead the day it shipped.
  The provider's own words are written to the identity provider's log and reach no interface: the stored event names only that a brokered login failed, which is what every brokered failure names.
  The deeper reason no such path could exist is that axonia never holds the client secret: it goes straight to the identity provider, which hands back only a mask, so axonia cannot test the credential itself with or without a browser.
  So the slice was re-cut against the fact axonia does hold, which is the expiry date, and a lapsed credential now reads as its own state rather than as an early warning.
  What that leaves undelivered is the string the item named: an administrator who runs a sign-in test against a lapsed credential still lands on the identity provider's error page, and only the console says why.

## Success signal

An Entra customer chooses SAML or OIDC from the catalogue knowing what each costs them, and the console says which one they are on.
Their SAML certificate rolls over without anybody touching axonia.
Their OIDC secret's expiry is on screen from the day it is saved, their administrators are told a month before it lapses, and if it lapses anyway the product says which credential died instead of "Unexpected error".

No customer's first notice that their SSO credential expired is their whole company being unable to sign in.

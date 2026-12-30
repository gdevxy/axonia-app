# ADR-0038: axonia ships code that runs inside Keycloak

- **Status:** Accepted (amended 2026-09-11 and 2026-10-06, see Amendments)
- **Date:** 2026-09-04
- **Scope:** Repository-wide (`backend/keycloak/`, `backend/` test harness, the production Keycloak image)
- **Roadmap:** [[docs/roadmap/0074-the-rename-that-made-a-stranger.md]]
- **References:** [[docs/adr/0014-enterprise-identity-configured-in-customer-tenant.md]], [[docs/adr/0036-the-edge-is-the-oauth-client.md]], [[docs/roadmap/0035-route-every-email-domain-a-connection-declares.md]], [[docs/roadmap/0072-keycloak-26-7-the-patch-line-moved-on-without-us.md]]

## Decision

**axonia builds and ships a Keycloak provider jar, and the identity provider it operates for its customers runs axonia's own code inside its process.**

The artifact is `axonia-keycloak-linking.jar`, built from `backend/keycloak/extension/`.
It holds one authenticator, registered under the provider id `axonia-sibling-link`, which links an arriving brokered identity to the local user already federated to the same **upstream subject** on a sibling alias of the same axonia SSO connection.
Everything else in that module exists to keep that one decision testable: `SiblingAliases` is a pure function over configuration, and `SiblingLinkAuthenticator` is the four Keycloak calls it takes to feed it.

Three properties are load-bearing and are what this ADR is actually recording.

**It targets Java 21, not the repository's Java 26.**
The image runs Red Hat OpenJDK 21.0.12, measured on the pinned image rather than read off a release note.
The Spring application's bytecode would not load into it, so the extension pom sets `<maven.compiler.release>21</maven.compiler.release>` and can never share a compilation unit with `backend/src`.

**It is version-coupled to the server it loads into, and the coupling is gated.**
The extension is compiled against `keycloak-server-spi`, `keycloak-server-spi-private` and `keycloak-services` at `provided` scope.
A jar compiled against a different minor than the server it loads into fails at class-load inside a running Keycloak, not at build time, which is the worst possible place for it to fail.
`KeycloakVersionPinTest` therefore holds every place to one version: the Dockerfile's single Keycloak `FROM` tag, `backend/compose.yaml`, and the extension pom's `<keycloak.version>`, while `SharedKeycloak` reads the Dockerfile's tag rather than naming one.

**The jar reaches every environment from this repository, and never from a developer's machine.**
Production compiles it in a Maven builder stage inside `backend/keycloak/Dockerfile` and copies it into `/opt/keycloak/providers/` before `kc.sh build`, so the image is reproducible from the repository alone.
The gate builds it at `process-test-resources` and `SharedKeycloak` copies it into the test container.
Local development mounts the same jar into the compose Keycloak.

The authenticator is put into the realm's authentication flow by `backend/keycloak/configure-first-broker-login.sh`, a permanent, idempotent script run with admin credentials.
It is not installed by backend code: flow management needs `manage-realm`, which roadmap 0072 deliberately dropped from the service account and which stays dropped.

## Context

Roadmap 0035 provisions one Keycloak identity provider per routable email domain, because `kc.org.domain` holds exactly one name.
Keycloak records a brokered link per **alias**, not per upstream provider.
So a company that renames itself moves every member onto a second alias of their own connection, where nothing recognises them: the default flow falls back to matching on the email address, and a rename changed that too.
The member is created as a second person with a new subject, silently, and axonia keys eighteen tables on that subject.

Four things were measured against a live Keycloak 26.7.3 before this decision was taken, because each of them would have made a cheaper answer correct.

- **No built-in authenticator links on the upstream subject.** All nine broker authenticators (`idp-create-user-if-unique`, `idp-auto-link`, `idp-detect-existing-broker-user`, `idp-confirm-link`, `idp-confirm-override-link`, `idp-email-verification`, `idp-review-profile`, `idp-username-password-form`, `idp-add-organization-member`) match on email or username. There is nothing to configure.
- **A provider created the way `KeycloakIdentityBrokerAdapter` creates one carries no first-broker-login flow of its own.** `firstBrokerLoginFlowAlias` is absent after a 201, not empty, so the provider inherits the realm's flow. Re-measured independently for the org-linked shape production actually produces.
- **Arbitrary identity-provider config keys survive a write.** `axonia.connection` round-trips verbatim, stored beside `clientId`, which is what lets the adapter tell the authenticator which providers belong to one connection.
- **The image runs Java 21.**

The first of those is the whole reason this ADR exists.
Every configuration-only route was checked first and none of them reaches the property that is needed.

### The tension with ADR-0036, stated rather than avoided

ADR-0036 considered a custom Keycloak `Authenticator` and rejected it in favour of moving the OAuth client to the edge, explicitly valuing "no compiled extension and nothing to re-validate on each Keycloak upgrade".
That judgement is not overturned here and it was right for that problem: the persistent session cookie could be made ours, at our own edge, where nothing about Keycloak's internals was involved.

This problem has no such move available.
The fact that has to be consulted, the federated-identity link between a local user and one alias, lives only in Keycloak's own store, and the moment it has to be consulted is inside a flow only Keycloak runs.
Anything outside the process is reacting after the sign-in has already happened, which is repair rather than prevention.
So ADR-0036's preference stands as a preference: axonia reaches for an extension when the alternative is worse, and this is the first time it has been.

### Rejected alternatives

**Backend mirrors the federated-identity link across sibling aliases.**
Axonia would `POST /users/{id}/federated-identity/{siblingAlias}` after a member's first sign-in, plus a sweep when a customer adds a domain.
No extension, no new build artifact, and it uses the `manage-users` grant the service account already holds.
Rejected because **it is repair rather than prevention**: it needs O(users) admin calls each time a domain is added, it puts admin-API work near the request path, and it leaves a window.
A member renamed before axonia ever mirrored their link is still split in two, silently, which is the exact failure this work exists to end.

**Connection-scoped username plus `idp-auto-link`, configuration only.**
Set the local username from the upstream subject with a username-template mapper, then auto-link.
Rejected on security, and this is the decisive rejection.
`idp-create-user-if-unique` checks **email before username**, and `idp-auto-link` cannot tell which of the two matched.
So any customer administrator could assert a victim's address on their own identity provider and be auto-linked into that account, across tenants.
Under ADR-0014 a customer configures their own identity provider, which means the set of people who can make an identity provider assert an arbitrary address is the set of customers.
It becomes safe only under realm-wide `duplicateEmailsAllowed`, whose blast radius (login-with-email, SCIM and invite lookups by email, social-signup users sharing the realm) is worse than the defect.

The chosen authenticator is the inverse of that trade.
It **never reads an email address at all**, and it only ever considers providers carrying the same `axonia.connection` value, which axonia itself wrote and which all point at one customer identity provider.
It can therefore only join two arrivals the customer's own directory already asserts are the same human.
An arrival on a different connection asserting an existing member's address still lands in the default account-linking path, unchanged, and that property has a drive of its own that fails when the connection comparison is deleted.

**`trustEmail`.**
Measured in `AliasLinkingProbeTest` before the design started: it changes nothing.
It governs whether Keycloak makes somebody verify an address, not whether it asks them to confirm joining two accounts.

**Reading the alias convention instead of a config key.**
`SsoAliases` already guarantees a derived alias can never collide with another connection's base alias, so parsing the alias would identify siblings correctly today.
Rejected because that convention exists to prevent collisions, not to be parsed, and reading it inside the Keycloak process would make a naming rule load-bearing for identity linking across a process boundary where neither build could see it drift.

**One Keycloak Organization per connection, with `kc.org.domain: ANY`.**
Rejected because the Keycloak Organization alias is the axonia organization id, carrying membership and the organization claim; splitting it per connection changes what an Organization means everywhere else.

**Making `backend/` a Maven reactor** to host the extension as a module.
Rejected: it would move every source file in the Spring application to satisfy one small jar.

## Consequences

- **A second Java build exists in this repository, and it is held to the same standard as the first.** The extension pom carries the backend's formatter, import sort, PMD and SpotBugs configuration, and a JaCoCo gate of 100% line coverage with a 90% branch floor. That is not decoration: it is what forced the sibling selection out of the Keycloak plumbing and into a pure function that can be tested without a server.
- **A missing jar fails loudly rather than quietly.** A mounted-but-missing jar is a silent trap, because Docker creates a directory and Keycloak shrugs. `MountableFile` throws on a missing host path, so the suite stops rather than running against a Keycloak that lacks the fix. Beyond that, `SharedKeycloak` runs `configure-first-broker-login.sh` against the test container in the same static initializer that starts it, and Keycloak refuses to add a flow execution naming an authenticator it does not know. A missing jar therefore fails the script, the initializer throws, and every Keycloak-dependent class in the suite reports the cause on its first line.
- **The gate proves the production script, not a copy of it.** The flow is not declared in a realm export. There is one implementation, and the suite runs it.
- **The production augmentation path is exercised, not assumed.** Testcontainers runs `start-dev`, which re-augments on boot; production bakes providers in at `kc.sh build`. A real `docker build` of `backend/keycloak/` was run once and logged Quarkus augmenting `axonia-sibling-link`, and the booted image's admin API returned the provider. No gate repeats that.
- **A deployment is not done when the image is.** A realm gains the flow only once `configure-first-broker-login.sh` has been run against it, in the same shape as `configure-web-client.sh` and `configure-operators-realm.sh`. Nothing gates that a deployed realm has it.
- **`KeycloakIdentityBrokerAdapter` now writes `axonia.connection` on every provider it upserts**, unconditionally, and `BrokerConfigAssertions` asserts it by equality against the connection's base alias. A connection that lost its marker reports unhealthy on its own page rather than losing members quietly.
- **The key `axonia.connection` is spelled out in three artifacts**: the extension's Java, the backend's Java, and a bash repair script. That duplication is deliberate, because the alternative is the Spring application depending on a Keycloak SPI jar compiled for a different Java release. It is held honest by the assertion above, which turns a rename of the key into an unhealthy connection rather than a silent split.

### What a Keycloak upgrade now has to do

Dependabot's `keycloak` multi-ecosystem group moves every pin in one pull request: the Dockerfile's single `FROM` tag, `backend/compose.yaml`, and the extension pom; `SharedKeycloak` reads its tag from the Dockerfile.
`KeycloakVersionPinTest` holds them equal, so that pull request arrives green with the integration suite already run against the proposed image.
(Amended 2026-11-12: Dependabot used to watch the Dockerfile alone, so every bump arrived red until a human copied the tag into the other three.)
Green CI is not the whole upgrade: on top of it, an upgrade now owes three things it did not owe before.

1. **Recompile the extension against the new SPI.** Removed or changed SPI surface fails the extension build, which runs both in the gate and in the Docker builder stage. This is the coupling working as designed. On 26.7.3 the enumeration deliberately uses `session.identityProviders().getAllStream(IdentityProviderQuery.any())`, because both `RealmModel#getIdentityProvidersStream()` and the no-arg `getAllStream()` are deprecated and the no-arg one silently narrows to authentication-type providers.
2. **Decide whether the flow copy is stale.** `axonia first broker login` is a snapshot of Keycloak's built-in first-broker-login flow taken on the day it was first installed. It does not track upstream. An ordinary re-run of the script is a verified no-op, so a Keycloak release that changes the built-in flow leaves the copy a version behind and the script still reports green. `RECREATE_FLOW=1` discards and retakes the copy. Nothing detects the staleness; a human has to decide.
3. **Re-measure anything the one-shot repair rests on before running it against a newer minor.** `backfill-connection-marker.sh` PUTs a provider's whole representation back with one key added, and its safety rests on Keycloak recognising its own `**********` mask rather than writing it over a customer's real client secret. That was measured on 26.7.3 with a negative control. No gate re-verifies it.

## Trade-offs

- **The blast radius of a bug in this jar is every federated sign-in.** It is mitigated by shape rather than by hope: a miss is `attempted()`, never a failure, so everything the authenticator does not recognise behaves exactly as it did before the class existed. The realm's social brokers carry no `axonia.connection` and reach that branch without a single federated-identity lookup.
- **Every first broker login now enumerates the realm's identity providers.** `connectionByAlias` is built before `SiblingAliases.of` can decide anything, so `identityProviders().getAllStream(IdentityProviderQuery.any())` runs and a map of every provider naming a connection is materialised on each arrival, a social broker's included; the miss then costs one lookup into that map. Under roadmap 0035 a realm holds one provider per routable domain, so that enumeration grows with the number of domains every customer has proved, not with the number of connections. It has not been measured, and it is on the first-broker-login path rather than on every sign-in, so it is recorded here as a known cost rather than as a problem: if it ever becomes one, the fix is to read the arriving provider's own connection first and enumerate only when it names one.
- **Two builds means two toolchains.** A contributor changing the extension needs a Java 21 compilation to succeed under a repository that is otherwise Java 26, and the Docker builder stage pins `maven:3.9.16-eclipse-temurin-21` by hand. Nothing polices that pin the way `KeycloakVersionPinTest` polices the Keycloak tag; a comment in the Dockerfile holds it.
- **The flow is realm-wide, so one binding governs every customer.** That is what makes the rollout additive with zero writes against customer configuration, which is what roadmap 0035's alias-permanence rule demanded. The cost is that a mistake in the flow is a mistake for everybody at once, which is why the script reads its own work back off the server and compares it against intent constants rather than against what it just sent.
- **The extension knows a fact about the backend that no compiler can check.** It knows that `axonia.connection` names a connection and that every provider carrying one value points at one upstream identity provider. That is an invariant maintained on the other side of a process boundary, by `upsertConnection`, and asserted on the other side of it too.

## Amendments

- **Amended 2026-10-06, routing moved onto the Organization.**
  The Context above says one provider per domain exists "because `kc.org.domain` holds exactly one name".
  Keycloak 26.8 removed that key and routes by the Organization domain's own binding instead; the one-provider-per-domain shape now stands for the reasons [[docs/adr/0056-email-domain-routing-lives-on-the-keycloak-organization.md]] records, and `SuccessionLinkAuthenticator` reads a domain's route from Keycloak's Organization model.
  The decision this ADR records is unchanged.

- **Amended 2026-09-11, a second authenticator.**
  The Decision above says the jar "holds one authenticator, registered under the provider id `axonia-sibling-link`".
  It now holds two.
  [[docs/roadmap/0073-the-company-changed-the-person-did-not.md]] added `axonia-succession-link`, which links an arriving brokered identity to the member who used to arrive through the connection this one **succeeds**, matching on the **email address** the customer's declared rewrite says that member holds.
  `SuccessionMatch` is its pure half, the way `SiblingAliases` is the first one's, and `configure-first-broker-login.sh` installs both executions in the same realm flow.

  The decision this ADR records is unchanged: axonia ships code that runs inside Keycloak, for the same reason and under the same three load-bearing properties - Java 21, a gated version coupling, and a jar that reaches every environment from this repository.
  What changed is the count, and the count was never the decision.

  One thing about the second authenticator does not follow from the first, and is why it is a separate class rather than a branch inside `SiblingLinkAuthenticator`.
  `SiblingLinkAuthenticator` **never reads an email address**, and the rejection of `idp-auto-link` above turns on exactly that.
  `SuccessionLinkAuthenticator` does read one, so it carries its own safety argument: the candidate must already hold a federated identity on an alias of the **predecessor** connection, and the relaxation runs only inside a window the customer opened, which travels on the provider as `axonia.succeeds.until` and fails closed inside the flow when it passes.
  The set of accounts a succession can reach is therefore exactly the set the predecessor connection already authenticated.
  Take that clause away and this becomes the `idp-auto-link` takeover the Decision rejected; `AliasLinkingProbeTest` drives it against a live Keycloak, and the mutation that deletes the clause turns exactly one drive red.

  Two consequences above gain a line.
  The key `axonia.connection` is spelled out in three artifacts; three more keys now join it - `axonia.succeeds`, `axonia.succeeds.domain` and `axonia.succeeds.until` - spelled out in the extension's Java and in `BrokerSuccessionKeys`, and held honest the same way, by a verification that asserts each of them against what the connection's row says.
  And a Keycloak upgrade's second owed item now covers two executions rather than one: `RECREATE_FLOW=1` retakes the whole flow copy, and a realm that has only ever run the older script carries neither execution until it is re-run.

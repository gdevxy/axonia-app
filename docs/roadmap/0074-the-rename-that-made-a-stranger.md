# Roadmap: The rename that made a stranger

- **Status:** Shipped
- **Stakeholders:** Member (primary, they lose their history to a change that was never about them); Customer IT admin (secondary, they add the domain and are given no warning); CoP Leader (secondary, their roster silently doubles)
- **Theme:** Enterprise / platform (identity)
- **Date:** 2026-09-04
- **Decision:** [[docs/adr/0038-axonia-ships-a-keycloak-server-extension]]
- **Origin:** Found while reading back [[docs/roadmap/0035-route-every-email-domain-a-connection-declares]].
  Fixing single-domain routing established that one connection can now cover several domains.
  It did not establish that a person crossing between two of them stays one person.
- **Sibling:** [[docs/roadmap/0073-the-company-changed-the-person-did-not]] covers the case where
  the identity genuinely changed. This item covers the case where it did not.

## Problem / Opportunity

A company renames itself.
It keeps the same Microsoft Entra tenant, adds `new.example` beside `old.example`, and rewrites
every person's address.
Nothing about who these people are has changed: the same directory, the same accounts, the same
stable object ids, which Entra keeps across a rename precisely so that downstream systems do not
lose track of anybody.

Axonia loses track of everybody anyway.

0035 provisions **one Keycloak identity provider per routable domain**, because Keycloak's routing
key `kc.org.domain` holds exactly one name.
Every one of those providers points at the same customer identity provider, with the same
configuration; only the alias and the domain differ
(`KeycloakIdentityBrokerAdapter.completeConfig`, `backend/.../internal/KeycloakIdentityBrokerAdapter.java:308`).
But Keycloak records a brokered link per **alias**, not per upstream provider.
So a member typing their new address is routed to the new domain's alias, arrives with no link on
it, falls into first broker login, matches no existing local user because their address changed
too, and is created as a new Keycloak user with a new subject.

Axonia keys a person on `(organization_id, user_id)`, where `user_id` is that subject
(`UserRepository.java:104`), and the subject is carried as a column in eighteen tables of the
baseline schema: memberships, contributions, loves, bookmarks, expertise signals, attendance,
topics, votes, artifacts, personal tokens.
The one place email is allowed to identify anybody reconciles a directory-provisioned row that has
**no** subject yet (`findActiveSublessByEmail`, `UserRepository.java:60`), so it cannot help a
person who already has one.
The member becomes two people, and the second one is empty.

Under SCIM it is worse rather than better.
The address change arrives as a PATCH matched on `externalId`, which updates the existing row's
email but never its subject; the sign-in then creates the second row anyway.
The directory keeps one row current while the product serves the other.

## What was measured

Five drives at a real `quay.io/keycloak/keycloak:26.6`, in `AliasLinkingProbeTest`.
Two aliases are cloned from the running `customer-acme` broker and stripped back to the shape
`KeycloakIdentityBrokerAdapter` actually provisions, so the providers under test carry no
`trustEmail`, no `syncMode` and no explicit first-broker-login flow, exactly like a customer's.
Routing is not exercised at all: `kc_idp_hint` names the alias directly, so the only variable that
moves between drives is which alias the person arrived through.

This table records the behaviour **before the fix**.
The pin moved to 26.7.3 later the same day, under
[[docs/roadmap/0072-keycloak-26-7-the-patch-line-moved-on-without-us]], and every drive from the
design onwards ran there; the probe now holds eight drives rather than five.

| Drive | Result |
| --- | --- |
| Same alias twice (control) | one person |
| Two different people, same alias (negative control) | two people |
| Second alias of the same connection, address unchanged | not recognised: stopped at "Account already exists" |
| The same, with `trustEmail` on | identical, `trustEmail` changes nothing |
| **Second alias, address renamed** | **two people, silently** |

- **The brokered link is per alias, not per upstream provider.** A person arriving on a second alias of the same connection is not recognised at all, even though the provider behind it is the same customer identity provider with the same configuration.
- **The address is the only thing standing between a second alias and a second person.** With it unchanged, first-broker-login falls through to matching on the address and stops the member at an account-linking screen. With it renamed there is nothing left to match on, and Keycloak creates a second person with no error, no interruption and no signal of any kind.
- **`trustEmail` is not the fix**, which was worth measuring rather than assuming: it governs whether Keycloak makes somebody verify an address, not whether it asks them to confirm joining two accounts, and the default flow always asks.
- A second, smaller finding falls out of the third row: even with no rename at all, a member who arrives on a different alias of their own connection is interrupted by an account-linking screen they then have to clear. It needs a rename to be reachable in practice, since a person's address is what picks their alias, but it is the same root cause.

**The probe's first green run was worthless, and that is worth recording.**
Three drives passed, and all three had actually failed on the same Keycloak error page; the
sign-in helper returned the page text when it could not reach the callback, and two identical
error strings compared equal and read as "still one person". The controls and the
alias-must-match assertion exist because of that.

## Why it matters

This split is not a fact about the world.
The customer's identity provider knows perfectly well that it is the same human and says so on
every sign-in, in a claim axonia already receives.
The split exists only because of how axonia registers its own routing, which makes it a defect
rather than a feature gap, and it is the kind that arrives as "SSO is broken" with a green health
check beside it: 0035's per-route verification asserts that every declared domain routes, and it
would pass while every member behind the new domain lost their history.

Company renames are ordinary.
Unlike its sibling item, this one needs no product decision, no admin action, and no user-visible
surface at all. The correct outcome is that nobody notices anything.

## What shipped

**A connection's routes now resolve to one identity.**
A member arriving on any alias of their own connection is recognised as themselves, by the upstream
subject their identity provider asserts, with no screen and nothing for anybody to configure.

Getting there meant axonia shipping code that runs **inside** Keycloak, which is a first and is
recorded as [[docs/adr/0038-axonia-ships-a-keycloak-server-extension]].
Every configuration-only route was measured first, and none of them reaches this property: all nine
of Keycloak's built-in broker authenticators match on email or username, and the email address is
precisely the value a rename destroys.

- **A provider jar, `axonia-keycloak-linking.jar`, built from `backend/keycloak/extension/`.** Java 21, because the image runs Red Hat OpenJDK 21 and the Spring application's Java 26 bytecode would not load into it. It carries the backend's own formatter, PMD, SpotBugs and coverage gates rather than an exemption, which is what forced the decision into `SiblingAliases`, a pure function testable with no server, leaving `SiblingLinkAuthenticator` as the four Keycloak calls that feed it.
- **The authenticator, `axonia-sibling-link`.** It runs as the first ALTERNATIVE of the "User creation or linking" subflow of a copy of Keycloak's built-in first-broker-login flow. It reads the arriving upstream subject and the arriving provider's `axonia.connection` value, finds the sibling aliases carrying that same value, and links to the local user already federated to that subject on one of them. **A miss is `attempted()`**, so everything it does not recognise, every social broker included, behaves exactly as it did before the class existed.
- **The linking key is the upstream subject, scoped to one connection, and it never reads an email address.** That is what makes automatic linking safe here where `idp-auto-link` would be a cross-tenant account takeover: only providers axonia itself provisioned for one connection carry that connection's marker, and all of them point at the same customer identity provider, so the authenticator can only ever join two arrivals the customer's own directory already asserts are the same human.
- **One jar, three consumers.** Production compiles it in a Maven builder stage inside `backend/keycloak/Dockerfile` and copies it into `/opt/keycloak/providers/` before `kc.sh build`, so the image is reproducible from the repository alone. The gate builds it at `process-test-resources` and `SharedKeycloak` copies it into the test container. Local development mounts the same jar. `KeycloakVersionPinTest` now holds **five** places to one Keycloak version rather than four, because a jar compiled against a different minor than the server it loads into fails at class-load inside a running Keycloak.
- **`backend/keycloak/configure-first-broker-login.sh`, permanent and idempotent.** It installs the flow copy and binds it as the realm's `firstBrokerLoginFlow`, then reads its own work back off the server and refuses to report success unless what landed is what was intended. It is a script rather than backend code because flow management needs `manage-realm`, which 0072 deliberately dropped from the service account and which stays dropped. `SharedKeycloak` runs that same script against the test container, so the gate proves the production script rather than a copy of it.
- **`KeycloakIdentityBrokerAdapter` writes `axonia.connection` on every provider it upserts**, unconditionally, including the unrouted base alias, and `BrokerConfigAssertions` asserts it by equality against the connection's base alias. A connection that lost its marker reports unhealthy on its own page rather than losing members quietly, which is the rule that class exists on.
- **`backend/keycloak/backfill-connection-marker.sh`, a one-shot repair.** Providers provisioned before the key existed are marked, because `upsertConnection` only touches a connection somebody edits, and without this the fix would work for every new connection and do nothing at all for the customers who have been here longest.

## The open questions, answered

- **Does the first-broker-login flow have to be per connection, or can one realm-wide flow serve every provisioned provider?** **Realm-wide, installed by script.** Flow management needs `manage-realm` and 0072 dropped it on purpose, so backend code cannot install a flow and should not regain the grant to. One binding then governs every connection, which is also what made the rollout additive.
- **What does this do to existing connections?** **Nothing. Zero writes against customer configuration.** A provider created the way the adapter creates one carries no `firstBrokerLoginFlowAlias` at all after a 201, absent rather than empty, so it inherits the realm's flow. Binding at realm level therefore reaches every connection already live without touching one of them. That was measured twice: once during the design, and again independently for the org-linked shape the product writes, with the same result. 0035's alias-permanence rule demanded exactly this and it is satisfied.
- **Is the upstream subject available and stable across both protocols?** **Answered for both, by a drive each.** OIDC links on the subject through the ordinary provisioned shape. SAML links on the NameID, proved against a purpose-built upstream service provider with a persistent NameID: the realm's existing SAML fixture pins an EMAIL-format NameID with `force=true`, which would have made subject linking indistinguishable from address matching and produced a drive that proved nothing. Both aliases federate through one entity id, because Keycloak mints persistent NameIDs per service provider, and the drive reads both federated links back off the admin API and asserts one opaque, non-email upstream id shared by both.
- **Does the email even refresh?** **Yes, and no production change was needed.** Measured three ways on the live server: with no email mapper the old address persists forever; with `syncMode: INHERIT`, which is what provisioning writes, the address follows the rename; with `FORCE` it also follows. `INHERIT` resolves to Keycloak's LEGACY default because provisioning writes no provider-level `syncMode`, and legacy runs the mapper on every login. The design had pre-authorised a change to `FORCE` if this failed; that pre-authorisation rested on a wrong premise about where the probe's mappers came from, and the change was correctly not made.
- **Was the guard real?** Yes, and it did its job. The two drives that recorded the defect said in their own failure messages that they flip the day the fix lands, and they were flipped rather than rewritten.

## What the drives proved

`AliasLinkingProbeTest` now holds **eight** drives, not five.
Two are controls, two were flipped from recording the defect to pinning the fix, and four are new.

- **The two flipped drives.** A renamed person arriving on the second alias of their connection is one person. A member arriving on a second alias with their address unchanged signs straight through rather than being stopped at "Account already exists".
- **The two controls are untouched**, and they are why a green run means anything here: this probe's first green run was three drives all failing on the same error page.
- **Removing the fix fails four drives.** Removing the realm binding reproduced the pre-fix behaviour verbatim, two subjects and both aliases back at "Account already exists"; restoring it returned everything to green and the script was restored byte-identical. That is the item's success signal, checked by reverting rather than by inspection. The reverting run itself measured **three** failures, `aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson`, `aSecondAliasOfTheSameConnectionRecognisesThePerson` and `trustingTheAddressChangesNothing`, and an earlier draft of this item said so. `aSamlMemberArrivingOnASiblingAliasIsStillOnePerson` was added afterwards and rests on the same realm binding, so the honest count today is four. The revert was not re-run to re-measure it.
- **SAML has a drive of its own**, described above, and giving the second SAML alias its own connection value fails that drive alone.
- **Two security properties are now separately guarded, by one drive each.** That nothing in the flow keys on an email address: an arrival on a *different* connection asserting an existing member's address is still stopped at the linking screen. And that linking is scoped to one connection: the same upstream person arriving on another connection's alias is **not** linked. The second drive exists because the first was measured and found not to guard what it appeared to. An address-impersonation arrival is stopped by a subject Keycloak has never seen, so it stays green even with the connection comparison deleted. Deleting that comparison fails only the second drive, and without it the cross-tenant scoping was unguarded end to end.

The production augmentation path was proved once by hand rather than assumed, because Testcontainers
runs `start-dev`, which re-augments providers on boot, while production bakes them in at `kc.sh
build` time.
A real `docker build` of `backend/keycloak/` logged Quarkus augmenting `axonia-sibling-link`, and
the booted image's admin API returned the provider.

## Success signal, met

One person, in a company that renamed itself, signs in with their new address and finds their
contributions, expertise, standing and impact exactly where they were, without anybody having
configured anything.
A drive proves it at a real Keycloak, and removing the fix makes that drive fail.

## What the app image build found

`backend/pom.xml` builds the extension so `SharedKeycloak` cannot copy a jar that is not there, and bound that to `process-test-resources`.
`backend/Dockerfile` runs `package -DskipTests`, which does not skip that phase, and its build context is `backend/` minus `keycloak/`, because the Keycloak image is built from its own directory.
So the app image reached for a pom it does not carry, and no gate builds that image.

The execution now carries `<skip>${skipTests}</skip>`: it exists for the test suite, so it belongs to the builds that have one.
`DockerfileBuildContextTest` reads the Dockerfile's `COPY` set against every pom execution the `package` lifecycle reaches, so the next path that leaves the build context fails the gate instead of the build.

## Still owed

- **No gate reads a running realm.** A realm gains the flow only once `configure-first-broker-login.sh` has been run against it, and providers created before the marker existed gain it from `backfill-connection-marker.sh`. The gate proves both scripts against a test container, which is not the same statement as a deployed realm having them; `backend/keycloak/README.md` says when to run each.
- **`RECREATE_FLOW=1` is deliberately not exercised by any gate.** It is a real destructive path with its own failure handling, and covering it would mean briefly unbinding the realm that every other Keycloak test class in the suite shares, which is a far worse trade than leaving one operator switch unmeasured. A deliberate exclusion, recorded so a later reader does not read it as an oversight. It is rehearsed by hand instead, and `die_unbound()` makes every failure inside that window say the realm is still on the built-in flow.
- **Nothing detects a stale flow copy.** `axonia first broker login` is a snapshot of Keycloak's built-in flow taken on the day it was first installed, and it does not track upstream. A future Keycloak upgrade that changes the built-in first-broker-login flow leaves the copy a version behind, and an ordinary re-run of the script is a verified no-op, so it reports green against the old snapshot forever. `RECREATE_FLOW=1` discards and retakes the copy, but that is a decision somebody has to remember to make. A gate diffing the copy against the live built-in flow would close this properly.
- **The backfill has a residual misclassification window.** It decides customer connection against social broker by Organization membership first and alias shape only as a fallback, so a provider would have to be **both** unlinked to any Organization **and** carry a hyphen-free alias to be missed. `upsertConnection` links every provider it ever touches, so reaching that state means a live connection untouched since before both the alias-prefixing change and organization linking existed. Narrower than the alias-only version risked, not closed.
- **The masked-secret behaviour the backfill rests on was measured on 26.7.3 only.** The script PUTs a provider's whole representation back with one key added, and its safety rests on Keycloak recognising its own `**********` mask rather than writing it over a customer's real client secret. That was measured with a negative control on the pinned version. No gate re-verifies it; re-measure before running the backfill against a newer minor.
- **`importEmail` in `AliasLinkingProbeTest` is a hand-written copy** of one entry from `KeycloakBrokerMappers.intendedMappers`, because a package boundary prevents sharing it, and nothing enforces that it stays in step with the real one.
- **Repairing members already split stays out of scope**, with 0073's escape hatch, exactly as this item always said.

## Incidental finding, not fixed here

A generic (non-Entra) SAML connection hits Keycloak's **Review Profile** page.
Provisioning's SAML mappers import email, displayName and groups but no firstName or lastName, and
only the Entra SAML arm imports names at all, so `update.profile.on.first.login: missing` fires on
any absent name.
Keycloak's OIDC broker auto-populates those fields from the standard `given_name` and `family_name`
claims at protocol level and SAML has no equivalent, so this is SAML-specific rather than a general
gap.

How often a member actually sees it is **not established**.
It was first read as happening on every login; that framing was judged likely overstated on review,
because Review Profile normally runs inside the first-broker-login flow, which would make it at
least once per member per **new** federated link rather than forever.
The probe absorbs the page so no drive is affected.
Somebody should spend two minutes checking it against a live stack before sizing it, and it
probably deserves a roadmap item of its own rather than living here.

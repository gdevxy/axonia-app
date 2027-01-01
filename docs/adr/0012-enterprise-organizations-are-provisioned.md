# ADR-0012: Enterprise Organizations are provisioned, never auto-vivified

- **Status:** Accepted, amended by [[docs/adr/0072-anybody-can-open-a-company]]: on axonia online a person can open a company too, and is then its first Owner
- **Date:** 2026-07-16
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

**An Organization is never created as a side effect of authentication.**
A token whose `org` claim names an Organization that does not exist is an error, not a creation trigger.
`CurrentToken` already fails closed on a missing claim, throwing `MissingOrganizationException`.
This decision extends the same stance to an unknown one: an unrecognized `org` claim fails closed too, instead of quietly minting a tenant.

**Every Organization is born complete or not at all.**
A single provisioning transaction creates the registry row, the role catalogue, at least one Owner binding, and the three reference vocabularies (community kinds among them) together.
A half-built Organization is worse than none, because it looks reachable and is not: it has a row in the registry but no Owner able to administer it and no community kinds to create a first community with.
`CommunityKindDefaults` already documents this dependency: without seeded community kinds, "a fresh hub cannot create its first community."

**Enterprise Organizations are provisioned by an operator, through a command, not self-serve.**
There is no signup flow that creates an Organization from a form submission or a first login.
This mirrors GitHub Enterprise Managed Users, where the enterprise account and its identity provider are established as part of setup and the first owner is handed over already configured, rather than assembled by whoever authenticates first.

**The first Owner binds to an IdP group, not a person.**
Provisioning creates a `GROUP` role binding whose `subject_id` is the customer's directory group, holding the Owner role.
Whoever is a member of that group is Owner on first login, and membership is resolved by Keycloak at token issuance, not fixed at provisioning time.
`role_binding.subject_type` already accepts `USER` or `GROUP`; the deleted `axonia-org-admins` seed was itself a `GROUP` binding, so this reuses a mechanism that has already shipped rather than inventing one.

## Context

The forcing constraint is timing: a customer's Organization must exist, with an Owner, before that Owner's SSO connection into their Entra directory has been set up, because setting it up is itself an administrative act only an Owner can perform.
A person-shaped Owner binding cannot resolve this chicken-and-egg problem.
Binding the Owner role to a `sub` requires a `sub`, and the customer's own directory cannot mint one until it is connected, which has not happened yet at provisioning time.

The alternative of bootstrapping the first admin through a different identity provider, such a social login, does not work either.
It would crown a `sub` issued by that other provider, but the person's later Entra login carries a different `sub` from a different directory.
ADR-0011 forbids resolving that mismatch by linking accounts on email, as part of its same-authentication-type constraint: identity is not merged across identity providers that authenticate differently.
So no person-shaped binding, created before Entra is connected, remains valid once Entra is connected.

A `GROUP` binding sidesteps this entirely.
It names the customer's directory group, not a person, so it needs no `sub` at provisioning time and stays correct across the moment the SSO connection goes live: the group already exists in the customer's directory, and once Entra is connected, Keycloak resolves its members and issues them tokens carrying Owner.

Until now, the `default` Organization was the only complete Organization in the system, and it only looked complete by accident.
An old migration chain, dating to ADR-0006's two-level model, hand-built its registry row, its `axonia-org-admins` GROUP Owner binding, and its vocabularies as seed data.
That seed has been deleted, because ADR-0011 established that `default` has no meaning in the collapsed single-boundary model and was never reachable in production.
Its removal leaves `OrganizationService.ensureOrganization(String)` as the only remaining path that creates an Organization, and that path auto-vivifies an `ENTERPRISE` Organization from a bare `org` claim with zero members, zero roles, and zero vocabulary.
Every Organization created this way is the half-built kind this decision rules out.

## Consequences

- `OrganizationService.ensureOrganization(String)` is removed or repurposed as a pure lookup; an unrecognized `org` claim becomes an error path, not a creation path.
- A new provisioning command becomes the sole entry point for creating an Organization, running the registry row, role catalogue, Owner binding, and vocabulary seeding in one transaction.
- Provisioning takes a customer's Owner directory group as an explicit input, rather than deriving an Owner from whichever token happens to arrive first.
- The `default` Organization's disappearance stops being a gap silently patched by auto-vivification; it is confirmed as intentional, since nothing recreates it implicitly.
- First login to a newly provisioned Organization works immediately for anyone already in the Owner group, with no further manual binding step.

## Trade-offs

- Onboarding a new enterprise customer now requires an operator to run the provisioning command; there is no self-serve enterprise signup.
- The command is the only creation path until a back-office surface exists, so provisioning is an engineering-mediated action, not yet a product feature the customer or a support team can trigger directly.
- Binding Owner to a group means axonia's Owner set is only as correct as the customer's group membership; axonia has no independent view of who should be Owner and trusts the customer's directory entirely for that decision.

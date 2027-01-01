# ADR-0072: Anybody can open a company

- **Status:** Accepted
- **Date:** 2026-12-31
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

A company on axonia online is opened by whoever is signed in, as a community is.
Naming the company and its first community is enough, and the person who opens it is its Owner.

This amends [[docs/adr/0012-enterprise-organizations-are-provisioned]], which held that only an operator founds an enterprise Organization and that its first Owner is a directory group.
Both stay true for a company with a contract, and for the Self-hosted edition.
What ADR-0012 says about birth is untouched: signing in never creates an Organization, and every Organization is born complete or not at all.

- **There is one kind of company.** How it came into being is a fact beside it, not a kind of its own. A company somebody opened and one an operator provisioned have the same roles, the same isolation and the same company login.
- **A company grows by a link.** It has at most one live invite link, valid for seven days. A reset replaces it at once. Holding `invite:write` is what makes and resets it, and only an Owner switches links on or off. They are on in a company somebody opened, and off in a provisioned one until its Owner decides.
- **A link lets people into the company, and may name one of its communities.** Whoever follows it becomes a Member of the company, and of that community when it is open. It gives no role.
- **A dead link says nothing.** Unknown, expired, reset, switched off and suspended have one answer.
- **A person owns at most ten spaces**, counting every community and every company they are an Owner of in person. A provisioned company counts as well.
- **An Owner deletes the company they opened.** They type its name, and no connection of a company login may be left, whatever its status. A directory does not stand in the way, and what it pushed goes with the company. A provisioned company is closed by the operator.
- **An account goes with a company only when nothing else is left of it**: no login of its own, no password and no other membership. Everybody else keeps their account.
- **A name is not an identity.** Any number of Organizations may carry the same name, and creating or renaming one never says that another has it. Only the address of a public community exists once. Keycloak allows each name once in a realm, so there an Organization is named after its id, with the name people gave it as the description. What people read always comes from the registry. An Organization created earlier keeps its plain name at Keycloak until it is renamed, and works the same.
- **The identity provider follows the database.** What has to disappear there is written down in the same transaction that makes it so, and repeated until it is done.

## Context

A company could only try axonia after somebody at axonia had provisioned it.
Communities had shown the other way for months: open one, share a link, and be at work within a minute.

[[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]] and [[docs/adr/0071-what-a-companys-login-says-counts-only-in-that-company]] removed what stood in the way.
Belonging to a company no longer takes the account from a person, and what a company's login asserts counts in that company only.

ADR-0012 bound the first Owner to a directory group because a provisioned company has no person in it yet.
A company that somebody opens has one: the person who opened it, with an account of their own.

Keycloak deletes the account of every managed member together with their Organization.
Deleting a company therefore has to decide about each of those accounts before the Organization goes, and has to survive Keycloak failing in between.

## Consequences

- An opening that fails leaves nothing in the database, and the Organization already made at the identity provider is removed.
- A company is gone for its members as soon as the deletion is committed, also while the identity provider is down. The rest follows within minutes of its return.
- No removal ever reaches an Organization that exists in the database.
- No join brings one back that is gone from it: while somebody is added at the identity provider, the deletion of the Organization waits, and nothing else does.
- A slow identity provider holds up only the people who are joining. A few of them are added at once, and whoever finds no place in time has joined all the same and is added when they try again on the page that is still open, or by the sweep that runs every 15 minutes.
- A removal, or a change from the directory, decides about every request as soon as it is committed here. The identity provider hears of it at once where a place is free, and otherwise from the same sweep.
- A company with a login cannot be deleted by accident, because the login has to be removed first. That is also what stops new managed members from arriving while it is being deleted.
- The last Owner of a company can make somebody else an Owner, or delete the company, before they erase their account.
- `OrganizationKind` keeps its two values, and nothing that asks about the kind had to change.

## Trade-offs

- Two companies can carry the same name, and nothing says which one the employer stands behind. A proved email domain is what tells them apart.
- Anybody holding the link can join until it expires or is reset. Naming addresses would be tighter, and slower than the way colleagues share things. An Owner who wants only the company login switches links off.
- The limit of ten is a guard against accidents and automation, not a plan. It is a setting.
- A name typed by the Owner is the whole confirmation of a deletion, and nothing is kept to restore from.

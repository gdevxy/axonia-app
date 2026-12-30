# ADR-0031: A member may override their mirrored avatar

- **Status:** Accepted
- **Date:** 2026-08-14
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

A member may supply their own profile picture, and when they have, **it is the picture the product shows**.

Concretely, a person's avatar resolves in one fixed order: the member's own override, then the mirrored photo, then their initials.
The override is a member-uploaded image stored in axonia's own object storage under its own key, recorded on `identity_user` in columns of its own beside the existing mirrored ones rather than replacing them.
Clearing it is a first-class act, not a deletion of the concept: a member who removes their override falls back to whatever the directory or their identity provider says today.

**The mirror keeps running underneath an override.**
Avatar reconciliation continues to fetch, compare and refresh the source photo on sign-in exactly as before, writing only the mirrored columns.
It never reads, writes, or garbage-collects the override.
The two pipelines coexist; what an override changes is which of them is displayed.

**This reverses a stated invariant.**
[[docs/product/identity.md]] recorded that a mirrored avatar is "a person's *attribute*, sourced from wherever their identity comes from, never self-declared here", and that a member whose photo axonia cannot mirror "shows initials, and that is accepted".
The first half of each sentence survives; the "never" and the "accepted" do not.

One invariant is deliberately **not** reversed.
A stored avatar still only ever names storage axonia controls: an override is bytes uploaded to axonia and served from axonia, never a third-party address persisted and handed to a browser.
The promise that rendering a page loads images from nowhere but axonia is unaffected, which is why this decision does not touch [[docs/adr/0025-every-response-carries-a-content-security-policy.md]].

## Context

The avatar pipeline was built mirror-only for a good reason, recorded in the avatar sync design: a person's identity is asserted by their provider and never collected here, so their picture should be too.
Signing in presents no profile form, and that is a property worth protecting.

The cost of that purity was named honestly at the time and accepted.
Axonia fetches an asserted picture only from a fixed list of hosts it federates with, and that list is axonia's own rather than derived per customer.
A member arriving through a generic (non-Entra) enterprise SSO connection therefore has **no mirrorable avatar at all**, permanently, through no choice of their own.
They are not a rare edge: they are every customer who federates something other than Microsoft Entra ID.

What made that cost acceptable was that widening the fetch list was the only alternative on the table, and it is a genuinely bad trade.
Fetching from arbitrary customer-supplied hosts is a server-side request the product would be making on a third party's say-so, and constraining it per connection means a live identity-provider dependency inside avatar syncing.
That reasoning still holds.

The alternative that was never considered is the obvious one: let the member hand the product the bytes directly.
An upload has none of the properties that made host-widening unattractive.
There is no outbound request to a host somebody else chose, no per-connection trust concept, and no new class of address to validate.
It is the same act the product already accepts for a community's badge and hero image, through the same storage port and the same validator.

Two narrower options were rejected.

Offering upload **only** to members with no mirrorable photo would preserve the invariant most literally.
It also makes the control appear for some colleagues and not others depending on which identity provider their employer runs, which is unexplainable in the interface and reads as a defect rather than a rule.

Keeping the invariant and **showing provenance instead** (naming the source, offering a refresh) is the cheapest option and was seriously considered.
It answers a question almost nobody asks, and it leaves the affected members exactly where they were.

There is a real asymmetry worth stating plainly.
For an Entra-federated member the directory is a genuinely better source than anything they would upload: it is current, it is the company's own photo of them, and it needs no maintenance.
For everyone else the mirror produces nothing.
A rule that makes the override always win is therefore slightly worse than optimal for the first group and transformative for the second, and it is the only rule that is the same rule for everybody.

## Consequences

- Identity gains a **write path for a personal attribute**, which it did not have before. The boundary statement that "there is no profile editor here because the profile is not the product's to write" narrows to display name and email, which remain the provider's alone.
- Avatar resolution has exactly one order, applied identically wherever a person is rendered, because it is resolved once when the profile is read rather than at each call site.
- An override is personal data on a table [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]] gates. Erasure deletes its blob alongside the mirrored one, the data export bundles it, and the footprint test learns the new column. The gate fails the build otherwise, which is the point of it.
- `ImageValidator` and `ImageUpload` move from `dev.axonia.community.internal` to `dev.axonia.media` (today `dev.axonia.media.api`), beside `MediaStorage` and `MediaTypes`. Validating image bytes is a media concern the moment a second context needs it, and the Modulith boundary forbids identity reaching into another context's internals for it.
- A member who never uploads anything sees no change whatsoever. The mirrored pipeline, its daily reconciliation budget, and its self-healing behaviour are untouched.

## Trade-offs

**A member can now be shown a picture their employer did not approve.**
This is the substance of what is being given up, and it is not hypothetical: in a corporate directory the photo is a controlled artefact, and an override is not.
It is accepted because the alternative is worse in a specific way: the members who most want a picture are precisely those whose Organization has given the product no way to show one, and refusing them protects a control their employer never actually exercised through axonia.
An Organization that wants directory photos enforced can raise it as a policy, which would be a further decision with a real requester rather than an imagined one.

**A stale override can outlive its truth.**
Someone who uploads a photo and forgets it keeps that photo while their directory picture moves on, and the product will not correct them.
Running the mirror underneath is what limits this: the correction is always one click away and always lands on something current, rather than on whatever was mirrored years ago.

**Storage grows with an unbounded population.**
Every member may now hold two blobs instead of one. The 2 MiB bound and the existing per-Organization deletion path keep this proportionate, and an override is deleted rather than orphaned when it is replaced or cleared.

**The product doc must be rewritten, not amended in passing.**
The avatar section of [[docs/product/identity.md]] is written around the invariant this reverses, across its ubiquitous language, its rules, and its capabilities. Leaving any part of it asserting "never self-declared" would make the document actively misleading, which is worse than it being incomplete.

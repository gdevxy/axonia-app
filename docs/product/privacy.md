# Product: Privacy (data subject rights)

- **Status:** Live - self-serve account erasure, self-serve data export, enterprise organization export, and the departed-member treatment all work end to end. Every table's personal-data declaration also names the **category** of personal data it holds, which is what keeps the published privacy notice from falling behind the data.
- **Context:** `dev.axonia.privacy` (backend) · `src/features/privacy` (frontend)
- **Roadmap:** [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]] · [[docs/roadmap/0046-the-public-trust-surface]] · [[docs/roadmap/0092-what-i-want-to-learn]]
- **Decision:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] · [[docs/adr/0020-rate-limit-state-is-shared-across-instances]] · [[docs/adr/0026-personal-data-categories-are-a-second-axis-on-the-footprint]] · [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]]
- **Updated:** 2027-01-01

## Purpose

axonia holds personal data about every member of every Organization: their identity, their contributions, their expertise signals, what they want to learn, their attendance, their recognition.
Attendance has two kinds: the "I'm going" signal a person gives, and the **audience** an organizer records of who was present at a held session, which is personal data about the person recorded and not something they chose to give.
The audience is visible only to organizers, to members where the community opens it, and to the person themselves, it is part of that person's own export, it is rewritten to the surrogate when they are erased, and it leaves with the Organization (see [[docs/product/events]]).
Privacy is the context that answers the two questions GDPR asks of that data on one person's behalf: hand them a copy of it, or erase them from it, without touching the Organization or the people around them.
It owns both surfaces a member ever meets for this - the Privacy section of Account settings' *Delete my account* and *Download my data* - and the one an enterprise administrator meets, exporting a whole Organization's data under a permission they grant themselves.
It is deliberately thin: the actual personal data lives in the modules that hold it, and privacy only orchestrates the export and the erasure across all of them, holds the language (data subject, surrogate, receipt, footprint) that names what it is doing, and keeps the one place a future feature is forced to declare what it just added.

## Ubiquitous language

- **Data subject** - the member whose personal data an export or erasure acts on.
  Always one person, in one Organization.
- **Personal data footprint** - what one bounded context declares it holds: every table it owns, the category of personal data that table holds, and every column of that table classified as an identifier, personal content, or affirmatively not personal, with what happens to it.
  The footprints, not any document, are the authoritative list; see [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]].
- **Data category** - the kind of personal data a table holds, said in the terms a person reading a privacy notice recognises rather than in the terms the schema uses: who you are, what you contribute, how you take part, what you know, what you want to learn, what you saved, when you contact us, when axonia contacts you, access and security, and what happened when you exercised a right.
  *What you want to learn* stands apart from *what you know* on purpose: an area a member named as one to learn is a wish, not a claim of expertise, and a reader of the notice should never find the two under one heading.
  Every table names exactly one, and naming it is not optional: a table that declares no category does not exist as far as the product is concerned.
  It is a **second axis over the same declaration, not a second registry** - classification and disposition answer what happens to a column when someone exercises a right, a category answers what kind of data is held, and the two cut across each other everywhere (a member's name sitting on a topic they proposed is an identifier, and it belongs under what they contribute).
  Because the category rides the declaration itself, it cannot drift from it the way a hand-kept list beside it could; see [[docs/adr/0026-personal-data-categories-are-a-second-axis-on-the-footprint]].
- **Category manifest** - the one place the categories are named, shared by both applications rather than restated in each.
  It is the hinge between what the platform holds and what the published notice says, and it is the repository's first artifact neither application owns.
- **Disposition** - what erasure does with one personal column: deleted with its row, anonymised to the surrogate, cleared to nothing, or retained because it names somebody other than the member (an axonia operator, say) and sits outside this regime entirely.
  A fifth disposition exists in the vocabulary for a column that would be withheld from export while surviving erasure untouched, but no column uses it today - every personal column so far either belongs to the member (exported and erased together) or sits on someone else's row (anonymised at erasure, absent from export).
- **Erasure** - a member removing themselves entirely: every hub they belong to loses their membership, their own content and identifiers are deleted, and everything the community's history depends on survives, unnamed.
  It is irreversible.
- **Surrogate** - the unnamed placeholder an erased member's surviving content is rewritten to, one per person per Organization.
  It replaces their identifier everywhere content of theirs survives, cannot be traced back to them, and cannot be reused, so two erased people are never confused with each other and one person's history is never split into several.
- **Anonymise versus clear** - two different fates for a personal column, chosen by what the column represents.
  A historical fact (who proposed this topic, who loved this contribution) is anonymised: the row survives, attributed to the surrogate, because it is community history.
  A live commitment (who is assigned to this open action item, who is facilitating next week's session) is cleared instead: nobody should appear to still be on the hook for something the person erased themselves out of.
- **Label** - the readable name an export emits where a foreign key used to carry the meaning: a community's name in place of its id, a session's title, a token's name.
  A label is declared beside the columns rather than among them and may never be named after a real column, because a label that shadowed one would displace the fact it was meant to explain.
- **Withheld from export** - a personal column that is erased with the member exactly like any other and is never printed in any download.
  Two kinds of column are withheld.
  One is a key into a system rather than a fact about a person: the keys a customer's directory and identity provider file someone under, and the storage keys of their avatar, belong to the member, so they cannot be declared not-personal, and they say nothing to the member, so no export carries them.
  The other is a snapshot of the member taken onto an operator-side record: the record is of something an operator did, not something the member did or asked for, so the member's details on it leave with them and appear in no export.
  An export carries a member's pictures themselves, not an address for them.
- **Erasure receipt** - the record that an erasure happened and what it touched: counts of rows deleted and anonymised, and any media left behind, with no name, subject, or email on it.
  It proves the act without becoming a second place personal data lives.
- **Departed member** - the umbrella for anyone no longer really here, rendered consistently wherever a name would otherwise appear: deactivated (their directory record still exists, marked inactive) or erased (no record exists at all).
  Both are excluded from anywhere the product suggests or picks a person to act, and both are shown, distinctly marked, anywhere the product is simply recounting who did what.
- **Personal data export** - a portable, human-readable package of everything the platform holds about one member, or, for an enterprise administrator, about an entire Organization.
  Delivered as a single download, assembled on request and never stored.
- **Export scope** - whether an export covers one member of an Organization, a whole Organization, or a person who belongs to no Organization at all.
  A person with no Organization still has data of their own: the record that they signed in, the ring they wear around their avatar, their onboarding, and any payment they made while axonia still charged; their export carries exactly that.
  The two share the same assembly per module; the scope only decides whether a member's own filter applies.
- **The asymmetry** - the deliberate difference between what export and erasure each reach.
  A member's export carries only what they authored or are the subject of, never content merely referencing them that belongs to someone else's action (three colleagues bookmarking their artifact is those colleagues' data, not theirs to receive).
  Erasure reaches further: it also touches those referencing rows, because a stray identifier of the erased person sitting on someone else's record still has to be anonymised, even though it was never exported.

- **Owned account** - an account with a way in of the person's own: Google, GitHub or a password.
  It decides who exercises the rights over it, whatever kind of Organization the person is in.
- **Vouching** - a company vouches for somebody when its login or its directory knows them.
  While it does, it answers for its part of their data; see [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]].

## Capabilities

- **A member deletes their own account.**
  From the Privacy section of Account settings, a member of a hub, or anybody who owns their account, sees the reasons erasure would be blocked before they ever commit to it, confirms by typing their own email, and is signed out into the marketing page once it is done.
  The action reaches every hub and every company the person belongs to, not just the one they started from.
- **A member downloads their own data.**
  From the same page, a member of a hub, or of a company that does not vouch for them, gets a package covering everything they are the actor or subject of, readable without any tooling and structured for a machine to parse.
- **A person who belongs to no Organization downloads and deletes their own data too**, from the same Privacy section, reached from where they land after signing in.
  Their package holds only what is theirs outside any Organization, and deleting reaches the same person-rooted records and their sign-in.
- **An administrator exports a whole enterprise Organization's data**, from its own page in the admin console, behind a permission granted like any other.
- **A departed member is never suggested, but is never erased from history either.**
  Someone who left, by deactivation or by erasure, drops out of expertise suggestions, speaker suggestions, coverage numbers, and any picker that offers a person to act - while their past artifacts, topics, and sessions remain exactly where they were, credited to a member the product now shows as gone rather than silently reassigning or hiding their work.

## Model & rules

- **Content survives anonymised; signals are deleted.**
  What a community reads - artifacts, topics, sessions, love, votes, attendance, audiences - survives an erasure attributed to the surrogate, because deleting it would silently move numbers everyone else relies on.
  What exists only to describe the departed person themselves - their membership, their expertise profile, their tokens, their own bookmarks - is deleted outright.
- **A live pointer is cleared; a historical fact is anonymised.**
  The same erasure treats an open assignment and a past contribution differently on purpose: nobody should look assigned to, or scheduled to facilitate, something an erased person can no longer be accountable for, while what they already did stays recorded.
- **One surrogate per person per Organization**, never resolvable back to them and never shared between two different erased people.
  It is what lets aggregate counts stay truthful without ever naming anyone.
- **An erasure is all-or-nothing within an Organization, and within the person's own rows, but not across Organizations.**
  Everything erasure does inside one Organization either happens or does not, and the same holds for the rows rooted at the person rather than at any Organization: a failure part way through leaves nothing half-erased for either.
  Across Organizations it is deliberately not one act, and cannot be, because each is its own isolated tenant and no single act can span two.
  A person belonging to three Organizations is erased one by one, and a failure at the second leaves the first genuinely erased.
  This is why the erasure receipt records what was reached rather than merely that erasure was attempted: a partial erasure that reported itself as a failure would be the worst available outcome, pointing the person in exactly the wrong direction.
- **The departed member needs no state of its own.**
  Whether someone is present, deactivated, or erased is read off the same directory record every other lookup already uses; an unresolvable identifier *is* the erasure signal, so there is no separate flag, table, or second source of truth that could drift from it.
- **Export and erasure are asymmetric on purpose.**
  A member's export is scoped to what is theirs; erasure reaches further, into other people's rows, because leaving a stray identifier behind after the person is gone would be an incomplete erasure, even though shipping it in an export would be somebody else's data.
- **Guards run before the button is even live**, not just before the delete: somebody a company vouches for, or whose account is not their own, cannot erase it while that membership lasts, because that company answers for its part of the data. The company is named. The sole owner of a community must transfer or delete it first, and the last owner of a company must make somebody else an owner or, when they opened it, delete the company first, named explicitly rather than left for the request to fail on.
  A membership that has ended never stands in the way, and what a company that vouched holds stays with that company.
  When the identity provider cannot say who owns the account, nothing is erased.
  In the Self-hosted edition every member belongs to its one Enterprise Organization, so self-serve erasure is always guarded there; the account itself is the company directory's, and axonia never deletes it.
- **Deleting a company erases what it held.**
  An account goes with it only when the company's login was its one way in and it belongs nowhere else, and then everything rooted at that person goes too.
  What is still to be removed at the identity provider is remembered by the Organization's identifier alone.
- **A departure is not kept for an account that is gone.**
  When the identity provider is told that somebody was removed or left, and answers that their account no longer exists, the record of it goes, because nobody is left to keep out.
  What a customer's directory decided about somebody stays for as long as the directory keeps them.
- **Images go once the deletion is saved.**
  A deletion of a community or a company that does not complete leaves every image where it was.
  The same holds for an image that is replaced or removed on its own: a picture of a person, a community's badge or hero, a reaction.
  An image the store could not delete at that moment is remembered by its key and tried again every few minutes until it is gone.
- **A conversion notice is the person's own and short-lived.**
  It names the person and the community that became part of a company, until they have seen it, leave, are removed, are switched off by the directory or are erased.
  Their export contains it while it is there.
- **Old payment records are kept, and stay within reach of these rights.**
  axonia online charges nobody, and the records of past payments are read by nothing else in the product; a small module, `dev.axonia.retired`, exists only to answer for them.
  A person's own export contains theirs, and erasure deletes their stored card details and leaves each past charge without a name.
  Closing an Organization deletes its old plan, card and customer reference, and keeps what it was charged as a record that names nobody.
- **A future feature cannot quietly leave personal data unaccounted for.**
  Every module that owns tables declares what is personal in them, and the build itself checks that the declaration is complete and that the export and erasure code actually agree with it.
  The limit is stated once, plainly, in [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]]: the check only ever sees what is in the database, never what a feature logs or sends elsewhere.
- **A new kind of personal data cannot quietly leave the published notice incomplete either.**
  The same declaration that says what a table holds also says which category it holds it under, and two gates hold the manifest between the data and the document: one asserts that every category any table declares is named in the manifest, the other that the published privacy notice carries a section for every entry.
  Adding a kind of personal data therefore fails the build, naming the section that has to be written rather than merely reporting a mismatch; removing the last table under a category fails too, until the entry and its section go with it, because a notice describing data no longer held is its own kind of untruth.
- **What the platform observes rather than being told is answered with transparency, not with a switch.**
  Almost everything axonia holds is something a member did on purpose: they captured, saved, voted, appreciated, or signalled they were coming.
  Following a community's knowledge out to the content itself is the one thing the product notices rather than being told, and there is deliberately no opt-out from it: an opt-out would bias the very reading it feeds, and a biased signal is worse than an honest undercount.
  What stands in its place is this context's own machinery, which is the reason the posture is defensible at all: the kind of data is declared, so the published notice is obliged to name it; the member's own export carries the record in full, including the part the community-level count leaves out; and what anybody else ever sees is a count that names nobody.
- **What that gate proves is narrow, and saying otherwise would be worse than having no gate.**
  It proves the notice mentions every kind of personal data the platform holds.
  It proves nothing about whether the stated purposes are the real purposes, whether the legal bases are the right ones, whether the retention periods match what the platform does, or whether the sub-processor list is current - those are prose a human keeps true, and the notice itself says so about the part most likely to rot.
  It also inherits the boundary above exactly: it sees the database, so a kind of personal data that only ever reaches a log line, a trace, or a third party is invisible to it.

- **An export carries facts, not keys.**
  A download answers what axonia holds about a person, and a surrogate key, a tenant id, an optimistic-lock version, a search vector or an object-storage address answers nothing a person asked.
  Those are the terms axonia files someone under, useful mainly to somebody enumerating a tenant, so the export drops them outright and keeps the timestamps, which are facts about when something happened.

  A foreign key that genuinely carried meaning is resolved rather than dropped.
  The module joins for a readable label and emits that instead, so a saved artifact names the community it lives in rather than the community's id, and every `*_id` that survives is either a label or gone.

  Nobody is named by identifier, including the person who asked.
  In a member's own export the subject columns are dropped; in a whole-Organization export they resolve to a display name and an address through one batched directory lookup.
  The manifest, the index page and the filename read the same resolved identity, so the three can no longer disagree about who an export is for.

  The build refuses a relapse at two altitudes: one gate reads the declarations and fails on anything naming an identifier, the other decompresses the assembled archive and fails on a tenant id, a subject or a directory identifier appearing anywhere in it.

## Boundaries

This context owns the **orchestration** of export and erasure - the two surfaces, the guards, the surrogate, the receipt, and the departed-member language - and the **personal-data footprints of every module that holds such data** collectively define what exists to be exported or erased.
It deliberately does **not** own:

- **The personal data itself.**
  Every module holding member content keeps holding it; privacy asks each one to export its own fragment and erase its own rows through a shared port, exactly as deleting an Organization asks every module to purge its own rows.
- **Whole-Organization erasure.**
  Deleting an entire Organization, rather than one member within it, belongs to that Organization's own context, as [[docs/product/hub]] does for a hub.
  That path satisfies erasure in bulk; this context is the finer-grained, member-initiated counterpart.
- **Who a departed member is shown as.**
  The label and the muted treatment are rendered by every context that lists people - [[docs/product/identity]] carries the underlying status through its directory lookups; this context only causes the status to exist by erasing the record.
- **The published legal documents themselves.**
  The privacy notice, the terms and the imprint - their text, their routes, and who axonia is as controller - belong to [[docs/product/legal]].
  This context owns the vocabulary that notice is obliged to speak in and the gate that forces a section to exist for every category; it does not write the sentences.
- **Which permission gates the Organization export.**
  The permission itself is defined and granted through [[docs/product/access]]; this context only requires it.
- **An operator-side erasure action.**
  Whoever owns their account exercises these rights alone, and a company answers the requests of the people it vouches for, so there is no operator equivalent of this surface and none is planned.
- **[[docs/product/mentoring]] adds three personal data categories**: availability, pairings with their journals, and words.
  A member's export carries what they wrote and the words written to them, and the organization export includes all of it.

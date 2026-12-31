# Product: Legal (the public trust surface)

- **Status:** Live.
  Three of the four documents - the privacy notice, the terms of use and the security page - are published.
  The legal notice is written and reachable at its own address but deliberately withheld from the public surface, because the controller's address is still a placeholder.
- **Context:** `src/cloud/features/legal` (frontend-only - no backend module)
- **Roadmap:** [[docs/roadmap/0046-the-public-trust-surface]]
- **Decision:** [[docs/adr/0023-indexability-is-an-allowlist-at-the-edge]] · [[docs/adr/0025-every-response-carries-a-content-security-policy]] · [[docs/adr/0026-personal-data-categories-are-a-second-axis-on-the-footprint]]
- **Updated:** 2026-12-31

## Purpose

Everything a stranger or a security reviewer could verify about axonia from outside used to be
either missing or unwritten. The hard part was already built - self-serve data export and
account erasure work end to end - and there was nowhere anybody could read that. This context
is the public half of that: the documents that say who axonia is, what it holds about a
person, who else touches it, and what terms apply, readable by anyone without an account.

It exists to convert obligations and behaviours the product already honours into something a
reader, a data subject, or a security questionnaire can check for themselves. It is a
publishing surface, not a policy engine: nothing here changes what the product does, and
everything here is answerable to what the product actually does.

## Ubiquitous language

- **Legal document** - one of the four documents this context holds: the **privacy notice** (what is held about a person, why, who else touches it, and how to get it back), the **terms of use** (what a person agrees to by using axonia), the **security page** (how axonia protects the data it holds, and its known limitations), and the **legal notice**, or imprint (who operates axonia and how to reach them).
  A sub-processor list and a browser-storage disclosure are *sections of the privacy notice* rather than documents of their own, because nothing outside the notice needs to address them by their own URL, and splitting them would only create two more places to rot.
- **Published** - whether a document is *offered* to the world, as opposed to merely written.
  A published document is linked from the marketing footer, listed for search engines, left
  indexable at the edge, and prerendered. An unpublished one is none of those, yet still
  renders at its own address for anyone who asks for it directly: the text is written, kept
  working, and readable - it is simply not advertised. Writing a document and publishing it
  are two separate acts, and the second is a decision this context makes rather than a
  consequence of the first.
- **Controller** - who is legally answerable for the personal data axonia holds. For an
  account that belongs to the person, and for the communities, that is axonia itself; for
  what is inside a company's Organization it is that company. Whether an account is the
  person's follows from how they can sign in, not from the Organization they are in; see
  [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]].
- **Controller identity** - who axonia is, as *one record* rather than prose repeated across four documents: legal name, whether it is a natural person or a company, address, two contact addresses, and an optional registration number.
  The two addresses are a privacy address, which a privacy notice is required to carry and which nothing else uses, and a support address, which is where every other document sends a reader.
  The support address is the one the product itself already offers in-app, and a test pins them equal rather than trusting two literals to stay in step.
  All four documents interpolate it, published or not.
  The documents speak about axonia in the third person for the same reason: the sentences have to read correctly whether the controller is a person or a company.
  The record is **incomplete** while any part of it is a placeholder - today, only the address - and that is what holds the legal notice back from being published; see the publication rule below for which fields each document actually needs.
- **Incorporation** - the expected transition from a natural person to a company. It is one
  edit to the controller identity, and no document is rewritten. That is the whole reason the
  identity is data.
- **Prerendered document** - a legal page whose real text is in the HTML of the first
  response, so a crawler, a link unfurler, and a reader whose browser runs no JavaScript all
  get the document rather than an empty shell. A legal document nobody's tooling can read is
  not published.
- **Content assertion** - the one sentence in each document whose absence means that document
  stopped working. The build checks for it, because nothing else would notice an empty page
  shipping.
- **Sub-processor** - a company that necessarily handles axonia's data on its behalf, because
  axonia runs on no hardware of its own. Named in the notice, one per line, with what it
  sees.

## Capabilities

- **Read a legal document without an account.** Every one of them is a public route; nothing
  about them assumes a session, an Organization, or a browser that runs JavaScript. That
  includes the unpublished one, which is reachable by its address even though nothing offers
  it.
- **Find the published documents from outside and from inside.** The marketing footer carries
  the privacy notice, the terms of use and the security page, and the privacy notice also sits
  on the Privacy section of Account settings, the same page as the two data-rights actions -
  reachable there for a hub session, without signing out to find it.
- **Be found by a machine.** The published documents are the first additions to the product's
  indexable surface since the landing page: they carry their own title, description and
  canonical address, they are listed for search engines, and a link to one unfurls as itself
  rather than as the app shell.
- **Learn what kinds of personal data axonia holds, in words a person recognises.** The
  notice has a section per category of personal data, and it is the same set of categories
  every table in the platform declares itself under, so it can be complete without ever
  naming a column.
- **Learn why there is no cookie banner.** The notice lists the three sealed sign-in cookies
  the edge sets and what axonia keeps in the browser, and states that it runs no
  analytics and no trackers - none of which needs consent. The reason is in the document
  itself so that a future reader does not "fix" the banner's absence.
- **Assess axonia's security without asking.** The security page states what is in place
  (hosting, transport encryption, tenant isolation, sign-in, permissions, content policy,
  change control, backups, data export and deletion), that axonia holds no certification,
  and its known limitations. It describes only what exists today, so a reviewer can take it
  at its word.
- **See where the data is, and where it can be reached from.** The notice separates residency
  from jurisdiction rather than resting on the first, and says which of the two an
  organisation is actually getting.

## Model & rules

- **Who axonia is is data; what axonia does is prose.** The controller identity is a single
  record all four documents read. No document restates it, so incorporating, moving, or
  changing a contact address is one edit that leaves every sentence intact.
- **A written document and a published document are two different things.** Every document
  declares whether it is published, and that one declaration decides everything the public
  surface does with it at once: whether the footer links it, whether search engines are told
  about it, whether the edge leaves it indexable, and whether it is prerendered. Nothing is
  advertised in one place and withheld in another, because there is only one thing to say.
- **A document is published only once the controller identity is complete for what it needs.**
  The privacy notice and the terms of use name who axonia is by legal name and a contact address, and both of those are real.
  The legal notice is the one document that cannot do without a postal address, and that field of the controller identity is still a placeholder, which is why it alone stays behind.
  So the legal notice stays written, kept working and reachable by its own address, and stays unoffered: not linked, not listed, not indexed, not prerendered.
  Publishing it is a short, deliberate change recorded beside the document itself, so the writing is never lost and turning it on is never archaeology.
- **The public surface is one declaration.** `PUBLIC_PAGES` in the frontend lists every page offered to the world - the landing page and each legal document this context marks published - and the sitemap and the prerender step both derive from it, so nothing is advertised in one place and withheld in another.
  The Cloudflare Worker's indexable allowlist is the one consumer that cannot derive from it, because the edge bundles independently and has no access to frontend TypeScript at runtime: it stays a literal, held in agreement with the declaration by a test that reads both from disk as text rather than by importing either.
- **The terms carry no conditions of sale.** axonia is free for a person and for an organisation, so they say that nothing is sold and that a coffee is a gift made on another site under that site's terms.
  There is no refund policy, and its old address leads to the terms.
- **Old payments are named for as long as their records exist.** The privacy notice says that axonia takes no payments, what is still held about earlier ones, and that the merchant of record holds its own.
- **A placeholder in an advertised document fails the build.** Once a document is published,
  the placeholder that held it back can never reappear in it silently: the build stops
  outright rather than shipping a document that names nobody. The harm being designed out is
  not the crawler - it is the person who clicks "Legal notice" on a live site and reads an
  instruction to fill something in.
- **A document nobody can read is not published.** Each published page is a document in its
  own right, prerendered from the shell that carries none of the marketing page's identity,
  and each carries a build-time assertion of the sentence that proves it rendered. A page
  that loses its text fails the build rather than shipping empty.
- **The notice speaks in categories, never in columns.** What kinds of personal data are held
  is not prose maintained by hand: every table declares its category, and the build fails if
  any declared category has no section here, or any section here has no table behind it. The
  categories and the gate are owned by [[docs/product/privacy]]; this context owns the
  sections that answer to them.
- **The documents state facts and leave the reasoning here.** They say what is held, who handles it, for how long and what a person can do, in as few words as that takes.
- **No gate covers the sub-processor list.** It is maintained by hand, which makes it the part most likely to fall behind a change in the infrastructure.
- **The text is self-drafted from what the product verifiably does**, not reviewed by a
  lawyer. It is structured so that a later review is an edit to content rather than to
  architecture. Every claim in it was written against the product's actual behaviour, and
  several were corrected during drafting because the behaviour did not match the claim.
- **These documents are public, and public here is exact.** Each published path is named
  individually on the product's indexable allowlist rather than admitted as a prefix, which
  keeps the fail-safe property that makes the allowlist worth having: a path nobody named is
  excluded, so an unpublished document is withheld by default rather than by remembering.

## Boundaries

This context owns **the four legal documents, the controller identity they share, their public
routes, and the decision of which of them is published**. It deliberately does **not** own:

- **The public list of pages offered to the world.** `PUBLIC_PAGES` is a declaration that sits above this context, alongside the landing page that [[docs/product/marketing]] owns.
  It derives its legal entries from which of this context's documents are published, but it is not itself part of this context, and this context no longer maintains a sitemap or an edge allowlist entry of its own.
- **The personal data, the categories, or the rights themselves.** What axonia holds, what
  category it falls under, and the export and erasure a member can actually exercise all
  belong to [[docs/product/privacy]]. This context publishes what that context makes true,
  and the notice points at the self-serve rights rather than describing a process to request
  them.
- **The pitch.** The marketing surface, its positioning and its calls to action belong to
  [[docs/product/marketing]]; this context only supplies the legal links its footer carries.
- **The controller split it describes.** That an account is the person's once it
  has a way in of its own, and that a company vouching for somebody holds back their erasure, is enforced in
  [[docs/product/privacy]] and [[docs/product/organizations]]; the notice reports it.
- **What a browser is allowed to load.** The policy that makes "axonia loads no third-party
  code" enforced rather than asserted is stamped at the edge on every response and is
  cross-cutting rather than this context's; it is recorded in
  [[docs/adr/0025-every-response-carries-a-content-security-policy]].
- **Anything a legal review would decide.** Which jurisdiction applies, whether an imprint is
  required at all, and whether the self-drafted text survives a company's legal review
  are open questions on [[docs/roadmap/0046-the-public-trust-surface]], not settled here.
- **A consent surface.** There is no cookie banner and no consent record, because there is
  nothing to consent to. If non-essential storage ever arrives, consent is its own piece of
  work, not a dormant gate built ahead of it.

Unlike most contexts, this one is frontend-only and has no backend module: its whole model is
who axonia is, which documents exist, and which of them are published - and it stores nothing
about anybody. It shares the
presentation the docs surface already uses rather than growing its own, a promotion that
second reader earned.

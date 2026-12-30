# Roadmap: The public trust surface

- **Status:** Shipped
- **Stakeholders:** Leadership / Sponsor (and their security reviewer); secondarily the anonymous visitor, and axonia itself as data controller
- **Theme:** Trust & compliance surface
- **Date:** 2026-07-30

> **Shipped 2026-07-31.** All three strands landed. There is now one avatar pipeline for every
> member - Microsoft Graph where an Organization federates Entra, otherwise the identity
> provider's asserted picture fetched server-side from a fixed allowlist of hosts - and what the
> product stores only ever names axonia's own storage, so no browser fetches an image from an
> identity provider. Every response from both edges carries a `default-src 'none'` content
> security policy, verified in a real browser, which caught a live third-party avatar leak two
> code reviews had passed. And a privacy notice, terms of use and legal notice are public,
> prerendered and linked from the marketing footer and the account menu, held true by a required
> data category on every table's personal-data footprint and two build gates over one shared
> manifest. Two things are deliberately unfinished: the controller's address is still a
> placeholder, so the build refuses to prerender the imprint, and members on generic (non-Entra)
> enterprise connections fall back to initials. See [[docs/product/legal]],
> [[docs/product/privacy]], [[docs/product/identity]],
> [[docs/adr/0025-every-response-carries-a-content-security-policy]] and
> [[docs/adr/0026-personal-data-categories-are-a-second-axis-on-the-footprint]].

## Outstanding: publish the imprint

The imprint is written, but withheld from the public surface.
`CONTROLLER.address` still carries the literal `FILL IN BEFORE PUBLISHING` placeholder, and a legal notice that names a placeholder is worse than none on a page whose whole purpose is what a stranger can verify.
So it is not linked from the footer, not in the sitemap, not indexable at the edge, and not prerendered.
It still renders at `/legal/imprint` for anyone who types the URL, so no work is lost.

To publish it, once a real legal address exists:

1. `frontend/src/cloud/features/legal/domain/controller.ts` - supply the address. Nothing below is safe until this is done.
2. `frontend/src/cloud/features/legal/content/imprint.mdx` - add the Effective line under the title, as the other documents print it, and set `EFFECTIVE_DATES.imprint` in `frontend/src/cloud/features/legal/domain/effective-dates.ts` to the publish day.
3. `frontend/src/cloud/features/legal/domain/legal-pages.ts` - flip `published` to `true` on the imprint entry. The full checklist lives here too.
4. `frontend/public/sitemap.xml` - add `https://axonia.dev/legal/imprint`.
5. `frontend/src/cloud/features/marketing/ui/MarketingFooter.tsx` - restore the "Legal notice" link, and update its test, which currently asserts the link is absent.
6. `edge/src/index.ts` - add `/legal/imprint` to `INDEXABLE_PATHS`, and move it in `index.test.ts` from the noindex case to the indexable one.
7. `edge/src/legal-pages.test.ts` - add `imprint` back to the slug list. The prerender script needs no change: it iterates the published pages, so step 3 is what makes it prerender the imprint.

## Problem / Opportunity

Everything a stranger can verify about axonia from outside is either missing or unenforced.
There is no privacy notice, no terms, no imprint, and no sub-processor list; the marketing footer carries no links at all.
The controller/processor split is already real in the product's behaviour, an enterprise member cannot self-erase because their employer is the controller of that data, but it is written down nowhere a customer can read.
Meanwhile a signed-in member's browser fetches their avatar directly from the identity provider's host, sending that provider the member's IP and the axonia page they are on, on every page view; and nothing prevents a future script from loading from an origin axonia does not control.

This item began as "we need a cookie acceptance banner", and the investigation says plainly that we do not.
axonia sets no cookies of its own, runs no analytics or tracking of any kind, and self-hosts its fonts; the only browser storage is sign-in tokens and user-chosen interface preferences, none of which requires consent.
Asking permission for cookies we do not set is theatre, and it is exactly the sort of detail a security reviewer notices.
The obligation that genuinely exists is the one underneath a banner: transparency about who we are, what we process, and who else touches it.

## Why it matters

The hard part is already built and gets no credit for it.
Self-serve data export and account erasure work end to end today, which most products at this stage cannot claim, and there is no public page where anyone can learn that.
This item converts work already done into something anybody can see, and closes a transparency obligation that applies to any public site processing personal data, independent of cookies.

Be honest about the size of the exposure: at this stage the realistic risk is a company that cannot approve axonia, or an unanswerable security questionnaire, not an enforcement action.
The stronger argument is timing.
A content policy that permits only origins we control is nearly free to adopt while the answer is "there are none", and turns into a fight the moment the first third-party embed is load-bearing.

## Sketch

Three strands, unified by the question "what can someone outside verify?".

A **legal surface** reachable from the marketing footer: privacy notice, terms, imprint, and the list of who processes what on our behalf, written to be read rather than to be survived, and pointing at the self-serve rights that already exist.
A **content security policy stamped at the edge**, so "axonia loads no third-party code" stops being a claim in a document and becomes something the browser enforces, in the same by-default-not-by-remembering spirit as the indexability allowlist.
And **no uninvited third-party requests from the browser**, closing the avatar path by extending the mirroring that already exists for one identity provider to the rest.

## Open questions

- Who is the controller, legally: a company or a natural person, in which jurisdiction? This decides what an imprint must contain and whether one is required at all.
- Is the notice self-drafted from what the product actually does, or reviewed by a lawyer before it goes public? The first is honest and fast; the second is what a company's legal review will eventually ask about.
- Should the legal pages be publicly indexable, and prerendered like the landing page is? They would be the first additions to an allowlist that has deliberately held at one entry.
- How does the sub-processor list stay true as infrastructure changes, without becoming another document that quietly rots?
- Can the policy be strict given the one inline script the theme needs before first paint, or does that force a weaker posture?
- What does mirroring social avatars cost in storage and freshness, and what should happen when someone changes their photo upstream?
- When analytics or product telemetry does eventually arrive, does consent get revisited as its own item, or is a dormant gate worth building ahead of it?

## Success signal

A stranger can reach a privacy notice from the footer and learn who holds their data and how to get it back.
A security reviewer's questionnaire can be answered from public pages rather than from a founder's email.
And on both the marketing page and a signed-in page, the browser makes no request to an origin axonia does not control, with the browser itself enforcing that rather than the codebase promising it.

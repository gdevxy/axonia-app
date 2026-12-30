# Product: Support (the report channel)

- **Status:** Live - a signed-in member can reach a "Support" affordance from the account menu at every breakpoint, and a "Get help" affordance from the Docs page menu on wide screens, and can report something broken, suggest an improvement, or email a question.
- **Context:** `dev.axonia.support` (backend) · `src/cloud/features/support` (frontend)
- **Roadmap:** [[docs/roadmap/0044-reaching-axonia-from-inside-the-product]]
- **Updated:** 2026-12-30

## Purpose

A member who hits a wall in axonia used to have nowhere to go from inside the product itself.
Nothing in the signed-in app said "something is wrong, tell us", so a broken feature ended in a shrug and a good idea never reached the team.
Support is the context that closes that gap: one "Support" affordance, reachable from wherever a member already is, that turns a problem into a reference they can quote back later.
Two of its three routes mail a structured report to a category-specific intake address; the third stays a plain conversation in the member's own mail client, for the question that is not a bug report at all.

## Ubiquitous language

- **Report** - what a member files: a one-line summary, a longer detail, and, only when reporting something broken, how badly it blocks them.
- **Blocking** - how much a reported problem stops the reporter from working, on a rising scale of minor, major, critical.
  The name is the severity everybody already recognises; the sentence beside each one describes the reporter's own experience, because that is what they can judge and a priority queue is not.
  It only applies to a report of something broken; a suggestion carries none.
- **Reference** - the short, quotable code handed back the moment a report is filed, in the shape `AX-` plus six characters.
  It is the one thing that ties a later email back to a specific report, and it is deliberately random rather than counted, so it never tells anyone how many reports axonia has ever received.
- **Receipt** - the proof, kept by axonia, that a member filed a report and what became of it.
  The receipt is not the report: it carries no summary, no detail, and no address, only that a reference exists, who filed it, and whether delivery succeeded.
- **Delivery** - whether a filed report actually reached the team: pending until the send is attempted, then accepted or failed.
- **Trusted context** - what axonia already knows about the reporter at the moment they file: their organization, their role, their permissions, and their address, attached automatically rather than asked of them again.
- **Support** - the one entry point offering all three routes: report something broken, suggest an improvement, or email a question.
  Labelled "Support" in the account menu; the Docs page menu entry and the dialog it opens still read "Get help".

## Capabilities

- **A member reports something broken.**
  They give a one-line summary, some detail, and how badly it is blocking them; axonia attaches who they are and where they were, and hands back a reference on success.
- **A member suggests an improvement.**
  The same form, without a blocking level, for an idea rather than a failure.
- **A member emails a question.**
  The third route opens the member's own mail client addressed to `support@axonia.dev` and closes the dialog; nothing is built or stored for this route.
- **A member gets a reference to quote later.**
  The reference is the thread that ties a follow-up email back to the original report.
- **Support is reachable from wherever a member already is.**
  It lives in the account menu, which renders at every breakpoint of every shell, and is also linked from the Docs page menu for the member already looking for help.
  The Docs link is a secondary affordance on wide screens only; the account menu is what makes the channel reachable everywhere, including on a phone.

## Model & rules

- **A report reaches the operator's mailbox for the two structured routes.**
  Reporting something broken or suggesting an improvement arrives as a mail whose subject carries the reference and the blocking level, and Cloudflare Email Routing forwards it to the operator's mailbox, hosted by Proton.
  Nothing downstream turns it into tracked work automatically; the operator reads and triages it by hand.
- **The reference always points at something axonia owns.**
  A report is recorded before delivery is attempted, so a reference is never handed out for something that turns out not to exist.
- **A delivery failure is unrecoverable on axonia's side, and the member retries.**
  axonia deliberately holds no summary, no detail, and no address on the receipt: delivery is owned entirely by the transport once it accepts the message, so there is no retry for axonia to perform and therefore no reason to keep a copy of somebody's prose, which could itself name other people, just to serve a retry that never runs.
  That trade only holds because the form never clears itself when a send fails: the member's typed text stays exactly where they left it, so asking them to press send again costs nothing.
- **Reporting is a channel for the signed-in, not a public front door.**
  Every signed-in member, in any organization, can file a report; a member who is not signed in, or who is locked out of the product entirely, has no way to reach this channel.
  That gap is real and is named rather than quietly accepted: the failure most worth reporting is sometimes the one that is keeping somebody out, and the remedy for that is a later roadmap item, not this one.

## Boundaries

This context owns the **report, its reference, and the receipt of its own attempted delivery**.
It deliberately does **not** own:

- **What happens to a report after it is sent.**
  Triage and follow-up happen in the operator's mailbox, downstream of delivery; axonia's part ends the moment delivery is attempted.
- **Storing what a member actually wrote.**
  The prose lives only for as long as it takes to deliver; axonia's own record is the receipt, never the report's content.
- **Erasing the trace of a report once it is delivered.**
  Erasing a member deletes their receipts, but the delivered mail sits in the operator's mailbox, outside anywhere axonia's erasure can reach, so it is deleted by hand.
  This is the same boundary [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] declares for itself: axonia's data-subject guarantees cover what axonia holds in its own database, and this context's receipt is deliberately all that is.
  What the module holds, column by column, is declared once, in the `SupportPersonalDataFootprint` bean; that declaration is the authoritative record, not this document.
- **A plain email conversation.**
  The question route is a mailto link into the member's own mail client; axonia neither stores nor sees that conversation at all.

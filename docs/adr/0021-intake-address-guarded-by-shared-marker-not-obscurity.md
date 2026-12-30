# ADR-0021: An address that auto-creates work is guarded by a shared marker, not obscurity or sender authentication

- **Status:** Accepted
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the axonia monorepo)

## Decision

An intake address whose incoming mail auto-creates work downstream, without a human deciding whether that work should exist, is never published anywhere: not in the UI, not in documentation, not in any copy a member ever sees.
It is configuration, not content.

Reaching that address is not itself the guard against abuse.
The guard is a shared marker: a random secret emitted as a line in the outbound mail body, which the downstream automation requires before it turns a message into tracked work.
Mail lacking the marker is discarded by the automation rather than acted on.

The marker must never be copied into the work item the automation creates.
A ticket, issue, or task body is the one place a shared secret would become readable by anyone who later gains access to wherever that work item lives, so the automation step that creates the item must be the one place the marker stops.

Neither address obscurity nor sender authentication (SPF, DKIM, DMARC) is the guard, and neither is treated as equivalent to the marker anywhere this decision is documented.

## Context

Some integrations wire an inbox directly into automation: mail arrives, and without any human reading it first, that automation creates a piece of tracked work from it.
axonia's support-report channel is the first instance of this shape ([[docs/roadmap/0044-reaching-axonia-from-inside-the-product]]): a report filed in-product is mailed to a category-specific address, forwarded by mail routing to a parser, which creates a labelled issue.

An address of this shape needs a different threat model than an ordinary mailbox, and the difference is easy to under-estimate.

**Authentication proves who sent a message, not that the sender is entitled to create work.**
SPF, DKIM, and DMARC establish whether a message really came from the domain it claims to be from.
They say nothing about whether the sender should be allowed to trigger automation on receipt.
Ordinary mail from an arbitrary address, never claiming to be anyone in particular, passes every authentication check that applies to it and is forwarded exactly as intended, because it never impersonated anything DMARC would catch.

**Any address reachable by ordinary mail is reachable by ordinary spam.**
An address that accepts mail from the general internet, which any address behind standard mail routing does, will eventually receive spam; this is true of every mailbox everywhere.
The difference that matters here is what happens next.
Spam landing in a human-read mailbox costs that human one delete keystroke.
Spam landing in an address wired straight into automation with no human in the middle becomes a tracked, labelled piece of work automatically, indistinguishable at creation time from a genuine report.
The asymmetry in outcome, not the presence of spam, is the actual risk.

**Obscurity is not a defence.**
A guessable local part at a known domain, of the kind a plausible category name naturally produces, is reached by dictionary-style probing of common addresses at that domain.
Nobody needs to harvest or leak the address first; the domain being known is enough.

**DMARC is worth having, and is not the same guard.**
A domain's DMARC policy, once at enforcement, closes a real but narrower hole: somebody replaying or forging a genuine intake message with a `From:` header claiming to be the protected domain itself.
It says nothing about the much larger volume of mail that never claims to be from that domain at all, mail from `anyone@anywhere`, which reaches the intake address, passes every check that applies to it because it never impersonated the domain, and is forwarded normally.
Describing DMARC and the marker as two co-equal guards is itself a hazard worth naming: that framing invites a future reader to conclude the marker can be relaxed because DMARC is "already handling" spoofing, when DMARC was never the thing standing between ordinary spam and an auto-created item.
The marker is the only guard doing that job.
DMARC remains worth enforcing for the narrower problem it does solve, most notably third parties phishing under the protected domain's name, but it is defence in depth here, not a substitute.

## Consequences

- Any future integration with the same shape, mail or otherwise arriving unattended and creating tracked work on receipt, is guarded the same way: a shared marker checked by the automation before it acts, never by the address being unpublished or by authentication on the transport.
- The address itself carries no confidentiality requirement; it can appear in configuration, logs, or infrastructure definitions without weakening the guard, because knowing the address was never the barrier.
- Documentation of this pipeline, wherever it is written, must preserve the ordering: the marker is the guard, authentication and obscurity are not, and DMARC is explicitly subordinate to the marker rather than parallel to it.
- The automation's creation step is a checked boundary: it must verify the marker is present before creating anything, and it must strip the marker before anything it creates is persisted or shown to anyone downstream.

## Trade-offs

- The marker is a single shared secret rather than a per-sender credential, so it authorises "this mail is legitimate intake" rather than "this specific sender is legitimate"; rotating it if it ever leaks requires updating both ends (the sender and the automation's filter) together, the same operational cost any shared secret carries.
- This decision does not defend against a marker that leaks from the sending side itself; if the value is ever exposed by a configuration mistake, it stops being a guard until rotated, exactly like any shared secret.

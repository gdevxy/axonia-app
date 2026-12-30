# ADR-0067: axonia online has no back office

- **Status:** Accepted
- **Date:** 2026-12-30
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Nobody operates axonia online from inside the product.
There is no vendor surface that lists accounts or people, provisions, suspends or closes an Organization, or acts as somebody else.

- The apps `backoffice/` and `bo-edge/`, the operators realm and every `/ops` route are removed.
- Impersonation is removed from the backend, the website and the support report. A signed-in session is always the person it names.
- A suspended or closed Organization stays refused on every request, because Organizations in that state exist.
- What the maintainer needs to see comes from telemetry, which carries opaque identifiers only (ADR-0035).
- The rows left by impersonation stay until they are dropped by a decision of their own. Until then `dev.axonia.retired` answers for them in erasure and closure, and nothing else reads them.

## Context

The back office existed to serve paying customers: to see who used the product, to open and close their accounts, and to stand in for them when they needed help.
axonia online is free and carries no guarantee of service (ADR-0066), so none of that is promised to anybody.

What remained was a cost and a risk.
It was a second website, a second Worker, a second realm and a second way to authenticate, each with its own deployment, secrets and runbook.
It could read across every Organization and enter any account, which is the most powerful access in the system, and the code base is about to become public.

This supersedes ADR-0015, which decided how an impersonation session is issued, and ADR-0054, which let two websites share one session core.
The core stays in `frontend/src/auth/core/` as the website's own.

## Consequences

- One edge, one website and one realm serve axonia online. Everything an edge does for `axonia.dev` is unchanged.
- The rule that some actions belong to the person alone needs no check of its own any more, since nobody else can hold their session.
- No route provisions a company Organization until company spaces bring one.
- Suspending or closing an Organization has no switch. In an emergency it is a change made directly on the database.
- Help is given by asking the person what they see, from what they choose to report.
- The Worker, hostname, realm and secrets in production outlive this change and are deleted by hand.

## Trade-offs

- **Problems are harder to reproduce.** Seeing exactly what a member sees was the fastest way to understand a report. Accepted, because no answer is owed within any time.
- **An abusive Organization cannot be stopped with one click.** The enforcement is kept so that a switch can be added again without redesigning it.
- **Keeping the back office private while the rest becomes public was rejected.** It would have left the most powerful code as the least reviewed, tied to a public code base it could break with every change.

## Amendments

- **Amended 2026-12-30, the records are dropped.**
  The maintainer decided that nothing left by the back office is kept.
  `V159` drops its audit log, the rows left by impersonation and the database role `axonia_backoffice_read`, and `dev.axonia.retired` now answers for the payment records alone.

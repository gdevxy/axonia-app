# ADR-0024: One SMTP transport for every message axonia sends

- **Status:** Accepted
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Every message axonia sends leaves over SMTP, whoever composes it.
The identity provider and the backend application use the same protocol, the same vendor, and the same credential; only the endpoint moves between environments.

| Environment | Host | Port | Auth |
| --- | --- | --- | --- |
| Local | Mailpit (`localhost:1025`, `mailpit:1025` from inside compose) | 1025 | none |
| Production | `smtp.resend.com` | 2587 | user `resend`, password is the Resend API key |

Port 2587 rather than 587 because the production host drops outbound 25, 465 and 587; Resend answers STARTTLS on 2587 and that is the port the Keycloak realm already uses.

This supersedes [[docs/adr/0022-application-owned-outbound-mail-over-resend-http-api.md]], which had the backend call Resend's HTTP API while the identity provider spoke SMTP to the same vendor.

## Context

axonia sends mail from two places: the identity provider sends invitations and account mail, and the backend application sends support reports to an intake address ([[docs/roadmap/0044-reaching-axonia-from-inside-the-product]]).
ADR-0022 gave those two different transports, and that difference turned out to cost more than it bought.

**One of ADR-0022's two arguments was refuted by our own deployment.**
It reasoned that SMTP is awkward because the production host blocks the standard submission ports.
That is true, and it is also already solved: the identity provider has been sending through Resend on 2587 since production went live.
A constraint the repository had already worked around cannot justify a second transport.

**The surviving argument was real but narrow.**
An HTTP call has a single read timeout as its ceiling, whereas an SMTP exchange is a sequence of steps whose timeouts apply per socket operation rather than as one deadline.
That matters on the support path, where a member waits on the send.
It is addressable with tight per-operation timeouts, and it is a smaller cost than the one the split imposed.

**The split made local development unreachable.**
Mailpit already sits in the local compose stack as the sink for every message the identity provider sends, and a contributor inspects it at `localhost:8025`.
A backend that speaks a vendor's HTTP API cannot use an SMTP sink at all, so support reports had no local destination: a developer either sent nothing, or pointed a laptop at the live API and risked filing a real report into the real intake.
The fix is not a second, dev-only transport, because that would leave local verification exercising a code path production never runs.
This feature had already shipped a defect past both full quality gates that only driving the real path caught; deliberately building a dev-only path invites exactly that class of defect back.

**Uniformity is worth more here than the timeout nicety.**
One transport means one credential to rotate, one place mail configuration lives, one set of failure modes to recognise, and a local sink that works for everything by construction.

## Consequences

- The backend holds no HTTP client for mail. Outbound mail is a `JavaMailSender` configured entirely through `spring.mail.*`, so the endpoint is configuration and never code.
- A report filed locally is inspectable in Mailpit beside identity-provider mail, on the same code path production runs, with no vendor credential on the machine and no way to reach a real intake address by accident.
- The Resend API key is a single deployment variable serving both senders, as an SMTP password in each.
- Any future sender in this repository uses SMTP too. A component that wants mail configures an endpoint; it does not choose a protocol.
- Because Spring Boot's own mail properties carry no validation and the binder does not fail on an unresolved `${...}` placeholder, the credential is validated separately at startup so a deployment missing the variable refuses to boot rather than failing on the first message a member sends.

## Trade-offs

- The ceiling on a send is now several per-operation timeouts rather than one deadline, so a pathological exchange can outlast a single read timeout. Connect, read and write timeouts are set tightly to bound it, but the worst case is genuinely looser than an HTTP call's.
- SMTP gives back less than an HTTP API does. There is no provider message id in the response and no structured error body, so a failure is a transport-level exception rather than a code axonia could act on differently. This costs nothing today, because a failed send is unrecoverable on axonia's side by design and the member retries.
- Both senders now depend on one credential. Rotating it is a two-service operation, and a mistake takes out invitation mail and support reports together rather than one of them.

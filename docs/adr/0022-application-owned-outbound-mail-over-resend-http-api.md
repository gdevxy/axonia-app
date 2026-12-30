# ADR-0022: Application-owned outbound mail goes over the Resend HTTP API, not SMTP

- **Status:** Superseded by ADR-0024
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the axonia monorepo)

## Decision

Any mail the axonia backend itself originates and sends, as distinct from mail sent on axonia's behalf by Keycloak, is sent over Resend's HTTP API: a plain HTTPS call on port 443.
It is never sent over SMTP.

This is the first instance of the axonia backend sending mail at all.
Every piece of mail the product sends today, before this decision, is sent by Keycloak: invite emails and similar are dispatched by asking Keycloak to send them, which is identity and access infrastructure, not the backend's own application code.
The support-report channel ([[docs/roadmap/0044-reaching-axonia-from-inside-the-product]]) is the first feature where the backend's own application code composes and sends a message, and it does so through `RestClient` calling Resend's HTTP API, following the existing outbound-client pattern already used elsewhere in the backend.

This decision is recorded now so that the next feature needing to send mail from backend application code does not have to rediscover the constraint below on its own; it should start from HTTP.

## Context

The backend runs on Railway, and Railway drops outbound TCP on the standard SMTP ports: 25, 465, and 587.
This is not hypothetical: Keycloak already sends mail over SMTP to the same Resend account and cannot reach it on the usual port 587, and instead reaches it on the non-standard port 2587.
The symptom of hitting a blocked port is a connect timeout, not an authentication failure, which makes it a specifically awkward failure to diagnose from inside application code, since it looks identical to a slow or unreachable host rather than a deliberately closed port.

A backend feature choosing SMTP for its own outbound mail would run into the identical constraint, and would additionally have to manage the full state machine of an SMTP dialogue (connect, EHLO, STARTTLS, AUTH, MAIL FROM, RCPT TO, DATA) under a port workaround, each stage its own place for a timeout or an error to originate.

An HTTP call on port 443 avoids that entire class of problem, since 443 is never blocked on this platform.
It also simplifies the failure mode the calling code has to reason about: the ceiling on the call becomes a plain HTTP read timeout, the support-report dispatcher uses five seconds, rather than a multi-stage protocol exchange that would need its own timeout handling at each stage.

## Consequences

- Backend application code that needs to send mail calls Resend's HTTP API, not an SMTP client, and budgets for a single HTTP read timeout rather than a multi-stage protocol exchange.
- The Railway outbound-port constraint that already shapes how Keycloak reaches Resend (via port 2587) does not need to be rediscovered by each new backend feature that sends mail; this decision states once, for the whole backend, that the answer is HTTP.
- Keycloak's own outbound mail is unaffected by this decision: it continues over SMTP on its already-established path, because this ADR is scoped to mail the backend's own application code originates, not to every path by which the product sends mail.
- A future feature evaluating how to send mail from the backend has one fewer open question: the transport is already decided, and only the message content and destination remain feature-specific.

## Trade-offs

- The backend now depends on Resend's HTTP API being reachable and correctly authenticated, which is a dependency the backend did not previously carry directly; a Resend outage or a misconfigured API key now surfaces as a backend-originated mail failure rather than only as a Keycloak-originated one.
- This decision is scoped to the backend's own outbound mail. It does not change, and does not need to change, how Keycloak sends the mail it already sends; the two paths remain independent, and a reader should not infer that Keycloak's SMTP path is deprecated by this ADR.

# ADR-0066: axonia online is free and collects nothing

- **Status:** Accepted
- **Date:** 2026-12-29
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

axonia online has no price.
Every member of every Organization may use every capability, and what a person may do depends on membership and permission alone.

- No code computes an amount, holds a card, or speaks to a payment provider.
- No capability asks whether somebody paid. The open core has no port for that question.
- The avatar ring stays, as a free choice of every person, in its own context `dev.axonia.ring`.
- Whoever wishes to can thank the author through a plain link to a separate site. axonia does not learn who did, and nothing in the product depends on it.
- The link exists in the Cloud edition only. The Self-hosted source and bundle never contain it.

The tables of past payments stay until they are dropped by a decision of their own.
Until then `dev.axonia.retired` answers for them in erasure, closure and export, and nothing else reads them.

## Context

This supersedes ADR-0030, which made axonia compute every amount and a merchant of record collect it, and ADR-0033, which let a person be a payer.
Both were sound answers to the question of how to charge.
The question itself is withdrawn.

Charging brought a second product along: prices per currency, discounts, renewals, declined cards, refunds, webhooks, a refund policy, and operator screens to correct all of it.
It came to roughly 39,000 lines with their tests, and to legal duties that one person has to answer for.
It also stood between people and the tool: an agent could only be connected by somebody who paid, and a company needed a negotiated plan before it could begin.

## Consequences

- A company can be opened without a commercial step, which the company spaces that follow depend on.
- The page policy admits no payment host, and the public surface has no webhook.
- The terms carry no conditions of sale, and there is no refund policy.
- Cost has no counterpart in income. Limits on use have to come from fairness and protection against abuse, never from a plan.
- Reintroducing a price is a new decision and new code. Nothing is kept switched off for it.

## Trade-offs

- The running cost is carried by the author, and coffee is not a plan for covering it.
- Removing the code instead of disabling it makes a return to charging expensive. That is accepted, because unused payment code still has to be secured, tested and explained.
- Old payment records outlive the code that wrote them for a while, which needs a small module whose only purpose is to let them be erased.

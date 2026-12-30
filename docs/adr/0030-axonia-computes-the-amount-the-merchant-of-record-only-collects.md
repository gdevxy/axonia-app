# ADR-0030: axonia computes the amount, the merchant of record only collects

- **Status:** Superseded by ADR-0066
- **Date:** 2026-08-09
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

axonia's own meter was the only authority on what an account owed.
The payment provider sat behind a port: it received an amount, a currency and a customer, and it collected, taxed and invoiced as merchant of record.
It was never told a rate, a quantity or a pricing rule, and it never computed a total.

## Context

Every daily reading carried the terms it was measured under, so a change of terms applied forward only and a bill was a sum over rows that never change.
A provider that computes the total itself would have broken that, and would have left two systems with an opinion on the same amount.

## Consequences

- There was one answer to what an account owed, and changing provider meant changing one adapter.
- Billing held no personal data and no card number, so erasing a member never had to reach it.
- axonia owned the arithmetic, and therefore its mistakes.

ADR-0066 withdrew the question: axonia online has no price.

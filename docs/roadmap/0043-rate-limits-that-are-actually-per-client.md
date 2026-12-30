# Roadmap: Rate limits that are actually per-client

- **Status:** Shipped
- **Stakeholders:** axonia operator / platform (internal, vendor-side); every Member and agent behind a shared limit, who feel it as an outage they did not cause
- **Theme:** Enterprise / platform
- **Date:** 2026-07-26

## Problem / Opportunity

Every rate limit the product enforces claims to be per-client and is not.
The limiter keys on the requesting address as the application sees it, and in production the application sees the edge, not the caller: requests arrive through the Cloudflare Worker and Railway, and the app declares no handling of forwarded headers, so every caller in the world resolves to the same key.
The limits therefore behave as one global budget shared by everybody.

That inverts what a rate limit is for.
A per-client limit contains one bad actor; a global one lets that actor spend everyone else's budget, so the defence becomes the attack.
Both places this exists today are anonymous or near-anonymous endpoints where that matters most: the agent context's authentication-failure limiter, and the impersonation handoff redeem introduced by [[docs/roadmap/0039-operator-impersonation-sign-in-as-a-customer-admin]].
The redeem budget was deliberately loosened when this was found, precisely because a tight shared budget would have been worse than a loose one: a scripted flood from anywhere could have locked every operator out of starting a support session.

## Why it matters

The value is honesty about a guard rail rather than a new capability.
Two mechanisms are currently documented and tested as per-client protections while being neither, which is the kind of gap that stays invisible until the day it is load-bearing, and which quietly caps how tight any future limit can safely be set.
It is also a prerequisite for anything that would want a real per-caller budget later: public or partner API surfaces, invite redemption, sign-in throttling, or per-Organization quotas all need a trustworthy notion of "who is calling" before they can be built.
This is a leading indicator, not a business outcome: nothing a customer can see improves, but a class of limit becomes buildable and two existing ones stop overstating themselves.

## Sketch

Teach the application to read the client address from the proxy chain instead of the socket, and make that trustworthy end to end rather than merely configured.
The trust part is the whole item: a forwarded header is caller-supplied unless the edge is known to overwrite it, so this is as much about confirming what the Worker and Railway actually do to inbound headers as it is about a setting.
Then re-tighten the budgets that were loosened for the shared-key problem, and decide whether address is even the right key everywhere: an authenticated caller has a better identity to limit on than their address.

## Open questions

- What the real proxy chain does today: does the edge overwrite the client-address header, append to it, or pass a caller-supplied one straight through? Everything else depends on the answer, and it cannot be established from the code alone.
- Whether address is the right key at all, or only the fallback for anonymous callers, with authenticated traffic limited per subject or per Organization instead.
- Whether limits belong in the application or at the edge. The Worker already sees every request and may be the more natural place for the anonymous ones, which would make this a topology decision rather than a Spring setting.
- Whether a shared in-memory window is still adequate once limits are real, given the product runs behind a platform that can run more than one instance.
- What a caller should be told when they are limited, and whether operators need any visibility into limits actually firing, which nothing offers today.

## How the open questions were answered

**The proxy chain question was not answered; it was made irrelevant.**
It is genuinely unanswerable as posed.
On the request arriving at our own Worker, `CF-Connecting-IP` is a contractual guarantee: Cloudflare's edge sets it from the connection and overwrites anything the caller sent.
On the Worker's outbound call the behaviour forks on whether the destination is itself behind Cloudflare, which is not knowable from this repository and not stable over time, and the platform's own router then rewrites forwarded headers again.
So the design reads the address at the one point where it is guaranteed, inside our Worker, and stamps a header we own.
Nothing downstream depends on what the chain does.

**Address is the anonymous fallback, not the general key.**
Of the product's four abuse budgets, the two that were correct already keyed on identity, and the two that were broken are anonymous by construction: a failed authentication has no subject to key on, and the call that grants authentication cannot require it.
There was no third case, so no general key-resolution abstraction was built.

**Limits stayed in the application.**
One place owns limiting, it remains covered by the backend quality gate, and the same primitive extends to per-subject and per-Organization budgets later.
What moved to the edge was not the limit but the *identity*: the Workers establish who the caller is, and the application decides what that caller may spend.

**A shared in-memory window is not adequate, and the seam for fixing it is now explicit.**
State is per instance, so more than one replica multiplies every budget by the replica count.
That is recorded honestly rather than solved, because the natural fix puts a database round trip on the anonymous authentication-failure path, which would turn a flood into write load: a limiter that amplifies the attack it guards.
It was solved after the fact, once it was clear the objection applied to a database round trip rather than to sharing as such: see [[docs/adr/0020-rate-limit-state-is-shared-across-instances]].

**A limited caller is told when to come back, and operators can see limits firing.**
Every refusal carries a retry hint, and each one is logged once and counted.
Operators read those counts, and the product's own view of who a caller is, from the back-office.

**One thing this work found that the item did not anticipate.**
Making the guard rail honest depended on the origin refusing anything that did not come through our edge, and the first implementation of that refusal would have accepted a secret that is committed in this repository, because an unresolved configuration placeholder binds as its own literal text rather than failing the boot.
That is recorded in [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge]].

## Success signal

A flood from one address is contained to that address: it exhausts its own budget and leaves every other caller unaffected, demonstrated against the real production proxy chain rather than in a test that talks to the application directly.

Met against a real running stack rather than a test harness: eleven redemption attempts from one address returned ten refusals and then a rate-limit refusal, while a second address attempting the same thing at the same moment was unaffected.

## Design

[[docs/adr/0018-the-origin-is-reachable-only-through-our-edge]] · [[docs/adr/0020-rate-limit-state-is-shared-across-instances]]

# ADR-0009: Org-visible community reads

- **Status:** Accepted
- **Date:** 2026-07-11
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Within an organization, communities are discoverable by every member.
Topics, sessions, the membership roster, policies, and session artifacts are readable by any org member regardless of whether they belong to the community in question.
Per-user participation signals are the exception to this rule.
The attendance roster is member-gated, aligned with its own write path, and any future per-user signal must follow the same precedent.

## Context

`security-review.md` Finding 6 found that the attendance-roster read was not gated on community membership even though the corresponding write paths (`signal`/`unsignal`) were.
Finding 13 generalized the observation across several read services and asked for an explicit, documented visibility decision so the pattern would not be mistaken for a bug.
A Community-of-Practice product lives from cross-community discovery: members need to find and browse communities, topics, and sessions they have not yet joined in order to decide whether to join.
Row-level security still hard-fences the organization itself, so no cross-organization leakage is possible; the decision here concerns visibility *within* one organization only.

## Consequences

The org-scoped reads in `TopicService`, `MembershipService.listMembers`, `CommunityService`, `SessionService`, and `ResourceService` are intended behavior, not missing membership gates.
The attendance roster is member-gated as the sole precedent for per-user participation data, and any new per-user signal introduced in the future must gate on community membership the same way.
If members-only communities ever become a genuine product need, this ADR must be superseded rather than quietly worked around.

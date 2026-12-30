# ADR-0015: Impersonation sessions are axonia-issued, not Keycloak-issued

- **Status:** Superseded by ADR-0067
- **Date:** 2026-07-26
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

An operator could sign in as a member for support, in a short, audited session that axonia issued and could revoke itself rather than obtaining it from Keycloak.

## Context

Keycloak's supported token exchange does not let a service act as another user, and its experimental successor asks that user for consent at every sign-in, which support cannot wait for.

## Consequences

- Keycloak stayed the only authority on who a person is, and held no right to act as somebody else.
- axonia was responsible for the safety of a credential it could have delegated.

ADR-0067 removed the capability: a signed-in session is always the person it names.

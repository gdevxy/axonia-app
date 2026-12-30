# Roadmap: The reply URL the second domain never had

- **Status:** Shipped
- **Stakeholders:** Customer IT admin (primary, they register the connection at their identity provider and cannot see what is missing); Members of the second domain (their sign-in is refused by the identity provider with an error only Microsoft explains); DevOps (the connection page reports the domain as routing)
- **Theme:** Enterprise integration (identity)
- **Date:** 2026-09-09

> **Why this exists.** Found on 2026-09-09 signing in locally with a second domain on a SAML connection at Entra.
> Entra answered `AADSTS50011`: the reply URL in the request did not match any registered for the application.

## Problem

Roadmap 0035 provisions one Keycloak identity provider per routable email domain, and each provider consumes assertions at its own endpoint, `{entityId}/broker/{alias}/endpoint`.
The connection console shows one ACS URL, built from the connection's base alias.
Every second and later domain routes through a derived alias whose endpoint the identity provider was never told about.

The failure is invisible from the console.
The Domains row reads "Routing sign-in" the moment a domain is proved and declared, because Keycloak did route it.
The sign-in test proves the base alias only, so "Last proved sign-in" says nothing about the later domains.
A member of the second domain is refused at the identity provider, and the administrator has no page that says why.

## What ships

The Domains and Connect sections become one Connect card, in the walk and in the summary.
The identity provider's registration sits on top, the domains under it, and every routed domain carries what the identity provider must be told about it and the proof that it was.

- A domain routed through a derived alias shows its own reply URL, with a copy button, on its row.
- Every routed domain has its own sign-in test, run through its own alias, and its own outcome.
- The row reads "Routing sign-in" only after a sign-in went through that route. Until then it reads "Sign-in not proved", and "Sign-in failed" after a refusal.
- The walk shrinks to Provider, Credentials (OIDC), Connect, Test. Finish sits on Test and needs a passed sign-in plus one routed domain.

## Success signal

An administrator adds a second domain to a SAML connection, copies the reply URL from that domain's row into Entra, runs the row's test, and sees the row turn to "Routing sign-in".
Before the test, nothing on the page claims a member of that domain can sign in.

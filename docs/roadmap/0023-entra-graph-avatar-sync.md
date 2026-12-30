# Roadmap: Entra avatars: Graph photo sync for enterprise users

- **Status:** Shipped
- **Stakeholders:** Enterprise Members (their face appears across the product);
  secondary: CoP Leaders (recognisable member directories), IT admins (Graph
  consent)
- **Theme:** Enterprise integration (identity)
- **Date:** 2026-07-06 · shipped 2026-07-07

## Problem / Opportunity

Avatars flow from the IdP via the OIDC `picture` claim (social logins, OIDC SSO
connections; shipped 2026-07-06). Entra cannot participate: it puts no usable
picture in tokens, and its userinfo `picture` is a Microsoft Graph URL that
requires an Authorization header, useless as a public image URL. Yet enterprise
users all have Teams/M365 photos. For an Entra-connected organization, every
member shows initials forever.

## Direction

Server-side photo sync via Microsoft Graph, reusing the existing
client-credentials Graph access (`EntraDirectoryAdapter` pattern):
`GET /users/{id}/photo/$value` (app permission `ProfilePhoto.Read.All` or
`User.Read.All`, admin consent), store or cache the bytes (respect
`@odata.mediaEtag`), serve them from an own authenticated endpoint (e.g.
`GET /axonia/users/{id}/avatar`), and point `identity_user.avatar_url` at it.
Natural hook points: SCIM/directory sync and the JIT provisioning debounce
window. Needs decisions on storage (DB bytea vs. blob store), refresh cadence,
and consent UX for the connecting admin.

## Follow-on: consent UX (shipped 2026-08-08)

The open question this item left - consent UX for the connecting admin - is now
answered. An Entra connection reports in the console whether axonia's Graph app holds
admin consent in the customer's directory, established by asking the directory rather
than assumed, and offers the administrator the link that grants it. Absent consent is
reported as its own state beside connection health, naming the capabilities it costs
(directory groups and corporate avatars) and stating that sign-in is unaffected.

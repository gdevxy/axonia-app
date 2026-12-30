# ADR-0005: Public-by-URL media storage

- **Status:** Accepted (where media is served from amended by ADR-0053 in `docs/adr/`, see Amendments)
- **Date:** 2026-07-11
- **Scope:** `dev.axonia.media` (backend)
- **Relates to:** `security-review.md` Finding 14

## Decision

`MediaStorage` serves genuinely public assets: badges, hero banners, and avatars.
These assets are public-by-URL, and the storage key embeds an unguessable UUID rather than relying on secrecy of the organization or community id it also contains.
No per-request authorization is applied at the media layer: in local mode the file is served by a static resource handler, and in production it is served by a CDN.
This is the intended design for decorative, non-sensitive media, not an oversight.

## Context

`security-review.md` Finding 14 observed that locally-served media has no authentication or org check on the `/media/**` path, and that cross-org isolation rests solely on the UUID in the key being unguessable.
The finding also noted that only decorative or public assets, badges, hero banners, and avatars, are stored through `MediaStorage` today.
Given that scope, treating these assets as public-by-URL matches how the product actually uses them and how a CDN would serve them in production.

## Consequences

Private or sensitive media must never be routed through `MediaStorage`.
If such a need arises, it requires an authenticated, authorization-checked endpoint rather than the static handler or CDN path that `MediaStorage` uses today.
The path-traversal guard protects the local adapter's filesystem contract, but it does not and cannot substitute for per-request authorization, which this ADR deliberately does not add.

## Amendments

- **Amended 2026-09-30, by ADR-0053 in `docs/adr/`.**
  Three sentences above describe where media was served from when this was written, and no longer hold.
  The file is served by the backend's media route, `/public/media/<key>`, in every mode; there is no static resource handler and no CDN reading the bucket.
  The media path is `/public/media/**`, not `/media/**`.
  Private media would need an authorization-checked endpoint rather than the public media route.
  The decision this ADR records is unchanged: media is public by URL, and the UUID in the key is the capability.
- **Amended 2026-10-01, by ADR-0053.**
  No table stores a media object's address: an address is minted from the key when it is read, and the columns that once stored one are dropped by `V119`.
  The CDN domain `cf.axonia.dev` is no longer named by either content security policy, and the bucket needs no public address, so the key is reachable only through the backend's media route.
  The decision is still unchanged.

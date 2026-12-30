# ADR-0058: Uploaded images are fitted in the browser and guarded by their header

- **Status:** Accepted
- **Date:** 2026-10-14
- **Scope:** Repository-wide (`frontend/` upload sites and the backend `media` module)

## Decision

**Every image upload has a maximum longest edge in pixels, beside its byte cap.**
The browser shrinks an oversized image to that edge before sending it, and the backend refuses anything still over it.

| Use              | Longest edge | Byte cap |
| ---------------- | ------------ | -------- |
| Community banner | 2560 px      | 5 MB     |
| Community logo   | 512 px       | 2 MB     |
| Avatar           | 512 px       | 2 MB     |
| Reaction image   | 256 px       | 128 KB   |

- **The browser fits.** `frontend/src/lib/fit-image.ts` decodes the picked file with `createImageBitmap`, which applies EXIF orientation, and redraws it at the maximum edge only when it is larger; a file already within bounds is sent untouched.
  The byte cap is checked after fitting, so a large phone photo that shrinks under it is accepted.
- **The backend guards.** `ImageValidator` reads width and height from the PNG, JPEG or WebP header and refuses an image over the edge with `IMAGE_TOO_LARGE`, or one whose header cannot be read with `INVALID_IMAGE`.
  It never decodes pixels.
- The two sides carry the same numbers; a new upload adds its edge to both.
- Images stored before this decision are not migrated.

## Context

A community banner uploaded as a 10087x7594 PNG passed the 5 MB byte cap, because PNG compresses flat imagery well.
Decoded, it is roughly 300 MB of pixels.
The join ceremony changes the staged card's clip-path every frame, Chrome re-rasterised the card, and an image that large never fits its decode cache, so it was decoded again on each frame: about 170 ms per frame, and the ceremony ran at 7 fps before its slow-frame guard cut it.
Every other page showing the banner paid the same decode, only once.
A byte cap bounds the transfer, not the cost of showing the image; only a pixel cap bounds that.

## Consequences

- No stored image is larger than its use can show, so the ceremony and every page render it from a decode cache.
- Uploads are smaller and faster, and an oversized photo is shrunk rather than refused.
- A client that skips the browser step, such as a script against the API, is refused rather than trusted.
- The server parses only a few header bytes, so no image decoder runs on untrusted input and no image library is a backend dependency.

## Trade-offs

- **Server-side resizing was rejected.** It is the more conventional single point of control, but it means decoding untrusted images on the server (a classic attack surface), a TwelveMonkeys plugin for WebP, handling EXIF orientation, choosing re-encode formats and qualities, and spending server memory and CPU on every upload.
  The browser does all of that natively.
- Resizing re-encodes, so an animated WebP larger than its edge loses its animation.
- Images already stored at full size stay heavy until someone replaces them; with almost no uploads in production, a migration was not worth its code.
- Avatars mirrored from an identity provider do not pass through the upload path and are not covered by the guard.

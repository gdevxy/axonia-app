# ADR-0053: Media is served by the backend from private storage, reached with the platform's identity

- **Status:** Accepted (amended 2026-09-30 and 2026-10-01, see Amendments)
- **Date:** 2026-09-29
- **Scope:** Repository-wide (both editions: `backend/`, `edge/`, `bo-edge/`, and every deployment's object storage)
- **References:** [[backend/docs/adr/0005-public-by-url-media]] · [[docs/adr/0010-production-deployment-topology]] · [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge]] · [[docs/adr/0025-every-response-carries-a-content-security-policy]] · [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]]

## Decision

**The browser never talks to the object store.
The backend streams every media object at `/public/media/<key>`, and the store behind it is private in both editions.**

| Concern | Decision |
| --- | --- |
| Who may read an image | Unchanged from backend ADR-0005: public by URL, the unguessable UUID in the key is the capability, no per-request authorization |
| Where the bytes come from | `GET /public/media/<key>` in the open `media` module, streamed from `MediaStorage.open`, through the edge like every other `/public` path |
| The URL a response carries | `axonia.public-base-url` + `/public/media/` + key, minted from the key when read. No URL is stored; `app.media.public-url` is retired |
| Which keys the route serves | Only keys shaped the way the backend itself writes them (a known prefix such as `avatars/`, `reactions/` or `communities/`, ids, and a UUID file name with an allowed image extension); anything else is 404 before the store is asked |
| Response headers | `Content-Type` from the key's extension, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`, `Cache-Control: public, max-age=31536000, immutable` (a replaced image always gets a new key) |
| Stores | `app.media.type=local|s3|azure-blob`, one adapter each behind the existing `MediaStorage` port, all in the open core |
| Credentials | The platform's identity by default: no key is configured for Azure Blob, and S3 falls back to the AWS default credential chain when no key pair is set |

The adapters and how each authenticates:

| `app.media.type` | Store | Authenticates with |
| --- | --- | --- |
| `local` | A directory, which may be a mounted volume | Nothing |
| `s3` | Anything speaking the S3 API: Cloudflare R2, AWS S3, MinIO, Ceph, Google Cloud Storage's interoperability endpoint | A key pair when `app.media.s3.access-key` and `secret-key` are both set; otherwise the AWS default chain (EKS Pod Identity, IRSA web identity, instance profile) |
| `azure-blob` | Azure Blob Storage | `DefaultAzureCredential`: AKS Workload Identity, a managed identity, or a service principal from the environment. There is no account key setting |

## Context

Backend ADR-0005 made media public by URL and served it from a public bucket behind a CDN (`cf.axonia.dev`, an R2 custom domain).
That was right for one operator running one SaaS.
The Self-hosted edition runs on infrastructure axonia does not choose, and a public bucket with static keys does not fit all of it, for three reasons:

- **Public buckets are off by default.** New Azure storage accounts disallow anonymous blob access and new AWS buckets block public access.
- **Storage can sit behind a private endpoint**, where a browser cannot reach it at all.
  Presigned or SAS links fail for the same reason, and would also have needed the store to mint them.
- **Static keys are not always available.** An Azure storage account can have shared key access disabled, and a managed identity cannot produce an S3 key pair.
  Azure Blob does not speak the S3 API either, so the S3 adapter alone cannot reach it.

Serving from the backend answers all three: the store stays private, only the backend's identity can read it, and the browser sees one origin.
It also removes a latent defect: three columns (`identity_user.avatar_url`, `identity_user.avatar_override_url`, `reactions.image_url`) stored absolute URLs, so changing the media host would have orphaned every stored picture.

The access model itself does not change.
The edge does not attach a bearer token to requests the browser makes on its own, so an `<img>` cannot reach an authenticated route.
Per-request authorization would mean fetching every image through script or signing every URL, for assets ADR-0005 already classified as decorative and public by URL; mail clients and the Cloud's public Hub pages also load these images with no session.
If private media is ever needed, it still needs its own authorization-checked endpoint, as ADR-0005 says.

## Consequences

- Both editions serve media the same way; the Cloud is not a special case the Self-hosted edition has to diverge from.
- The CSP's `img-src` is `'self'` in the app edge of both editions; the back office names the app's origin instead of `cf.axonia.dev`.
- The R2 bucket's public domain is turned off after the switch; mails sent before it lose their badge image, whose alt text is the community name.
- A new store is one adapter class behind `MediaStorage`, chosen by `app.media.type`, with no change anywhere else.
- `local` mode serves through the same route instead of Spring's static resource handler, so development exercises the production path.
- The Self-hosted operator grants the backend's identity "Storage Blob Data Contributor" on one container, or the S3 equivalent, and configures no storage secret.

## Trade-offs

- **Every image read goes through the backend.**
  The responses are immutable and cacheable, so browsers fetch each image once; in the Cloud, Cloudflare can cache `/public/media/*` at the edge.
  Backend CPU and egress still rise compared with a CDN reading the bucket directly; accepted, because one serving path for every store is simpler than one per store.
- **Azure SDK dependencies ship in both editions**, because the open core holds every adapter.
  Accepted over a separate adapter module, because the open core stays one library and the SDK is inert when `azure-blob` is not selected.
- **No native Google Cloud Storage adapter.**
  Google Cloud Storage is reachable through its S3 interoperability endpoint with HMAC keys, which are static; a native adapter using Workload Identity waits for a company that needs it.
- **Workload Identity itself is proven only against a real tenant.**
  The adapter is tested against Azurite with a shared key; the token path is a manual check.

## Amendments

- **Amended 2026-09-30, from building it.**
  The step-level plan settled three things this ADR had left open or had wrong, and the build found a few more.
  The decision recorded above is unchanged: the browser never talks to the object store, and the backend streams every image from a private store.

  **The address a response carries is a path on the page's own origin.**
  The row "The URL a response carries" now reads: a path on the application's own origin, `/public/media/` + key (prefixed with the path of `axonia.public-base-url` when the application is served under one), minted from the key when read.
  A mail, which has no origin to resolve against, carries `axonia.public-base-url` + `/public/media/` + key.
  No URL is stored, and `app.media.public-url` is removed.
  This matches "the browser sees one origin" better than an absolute address did, and it lets a local page load images from its own dev server.
  There is one type for each form, `MediaLinks` for the path and `AbsoluteMediaLinks` for a mail, and `MediaAddressFormTest` names the packages that must use the second.

  **A shared cache keeps an image for a day, not a year.**
  The response headers row now reads `Cache-Control: public, max-age=31536000, s-maxage=86400, immutable` (a replaced image always gets a new key); a shared cache revalidates daily, and a conditional request is answered only after the store confirmed the object still exists, so an erased picture leaves every shared cache within a day.
  The store is asked for the object's length, never for the object: a `HEAD` on S3, a properties call on Azure, a `stat` on disk.
  At the Cloud's edge the Worker stores images with Cloudflare's Cache API, whose `put()` honours `Cache-Control` as Cloudflare's own Cache-Control directives define it, under which `s-maxage` overrides `max-age` ([Cache API](https://developers.cloudflare.com/workers/runtime-apis/cache/), read 2026-09-30).

  **The back office names no media host.**
  The Consequences line about the content security policy now reads: the CSP's `img-src` names no media host in the app edge of either edition.
  The back office shows no uploaded image, so its policy names none either, rather than the app's origin: a stale allowance reads as a requirement to the next person who edits it.
  Both policies keep `cf.axonia.dev` until the deploy that drops the stored URL columns, so a rollback of the first deploy still renders every picture.

  **Further consequences.**
  - Behind the Cloud's edge the media route's own policy, `default-src 'none'; sandbox`, replaces the application's for `/public/media/*`, and the Worker caches a `200` for those paths.
  - The personal data export no longer carries an avatar's address; it carries the picture.
  - A local page loads its images from its own origin, and the dev server proxies `/public`, so images need no tunnel.
    The API calls that return those paths still go where `VITE_API_BASE_URL` points; the backend guide says how to run with the tunnel down.
  - The Context above names the reactions column `reactions.image_url`; it is `reaction_definition.image_url`.
  - An S3 store may name a region (`app.media.s3.region`, default `auto`, which alone requires `app.media.s3.endpoint`) and ask for path-style addressing (`app.media.s3.path-style`).
    The key pair is both set, or both left out to use the platform's identity; a key set to an empty value refuses the boot, so an emptied deployment variable never falls through to an identity the platform may not give.
    On AWS the backend's identity needs `s3:ListBucket` on the bucket as well as `s3:GetObject`, `s3:PutObject` and `s3:DeleteObject` on its objects: without it AWS answers a deleted image with 403 instead of 404, and the route answers 500 instead of 404.

  **Further trade-offs.**
  - **A `Range` request is answered with the whole object.**
    Images are at most 5 MB and no client needs a part of one.
  - **A response built for a reader outside the application's pages must ask for the absolute address.**
    Today that is mail only.
    A page on another origin, the back office included, cannot use the path form.
  - **The Azure client gives up on a store that stops answering after three tries of thirty seconds each**, rather than the SDK's unbounded try, so a hung store holds a request for under two minutes.
    `AZURE_TOKEN_CREDENTIALS=prod` keeps the credential chain to the platform's identity and a service principal the environment names, without the developer tools.
  - **The Azure adapter holds up to 256 KB of an object in memory per open request**, the first block it reads; the other stores hold a 16 KB copy buffer.

- **Amended 2026-10-01, when the stored addresses were dropped.**
  `V119__media_url_columns_dropped.sql` drops `identity_user.avatar_url`, `identity_user.avatar_override_url` and `reaction_definition.image_url`, so no table stores an image's address.
  It drops `reaction_definition.image_url` first, so that the busy `identity_user` is locked last.
  It then drops the trigger `trg_identity_user_retire_avatar_address` and its function before the two avatar columns: `V118` added them to clear a stored address whenever its key changed during the switch, the function reads the two avatar columns, and left in place it would fail every avatar update.
  Neither content security policy names `cf.axonia.dev` any more: the app edge's `img-src` is `'self' blob: https://*.paddle.com`, and the back office's is `'self'`.
  The R2 bucket needs no custom domain any more, so it has no public address at all.
  After this deploy no build older than the one that stopped reading the columns can run against the schema.

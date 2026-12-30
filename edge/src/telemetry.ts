// Browser telemetry lands here rather than at the vendor, for four reasons that all matter.
// The Worker already ships `connect-src 'self'`, so a same-origin endpoint needs no CSP edit -
// and no gate in this repo can see a CSP mistake. The Grafana credential stays a Wrangler secret
// instead of shipping in a public bundle. A first-party path is not on any blocker's list, so
// coverage does not silently collapse. And scrubbing happens once, here, rather than being asked
// of a browser that cannot be trusted to do it.
//
// Faro does NOT speak OTLP: it posts its own JSON to a Faro collector URL. This Worker's own
// spans go to OTEL_ENDPOINT in OTLP/JSON. Two destinations, two formats, deliberately one file.

export interface TelemetryEnv {
  FARO_COLLECTOR_URL: string;
  OTEL_ENDPOINT: string;
  OTEL_AUTH: string;
  TELEMETRY_LIMITER?: RateLimit;
}

// A denial-of-service backstop. The figure is bytes, and it is enforced as bytes: the body is read
// through a counting reader rather than with `.text()`, because a request sent chunked carries no
// content-length, and buffering one unconditionally leaves memory bounded by nothing nearer than
// Cloudflare's 100 MB request limit inside a 128 MB isolate. content-length is still checked first
// where a client offers one, since that is the only check that can refuse a payload without
// reading a byte of it.
const MAX_BODY_BYTES = 64 * 1024;

// JSON.parse copes with nesting that this file's recursive walk cannot: four kilobytes of brackets
// is around two thousand levels, and workerd's stack is smaller than Node's. An overflow thrown
// during the scrub would be synchronous, so it would escape route() and withPolicies() in index.ts
// and Cloudflare would answer 1101 with none of the security stamps attached. Anything deeper than
// this is replaced with null rather than walked. Faro's own payloads nest a handful of levels.
const MAX_DEPTH = 64;

const noContent = (): Response => new Response(null, { status: 204 });

// An allowlist, mirroring AttributeAllowlist on the backend and for the same reason: a field Faro
// adds in a future release is excluded before anyone thinks about it. Everything a browser sends
// is attacker-controlled as far as this Worker is concerned, so forwarding a payload verbatim
// would make the scrub a comment rather than a control.
const PERMITTED_META = new Set([
  "app",
  "session",
  "sdk",
  "browser",
  // osMeta is one of Faro's default metas, so every payload carries {name, version} parsed from
  // the user agent. Omitting it here dropped a field the browser was already sending, which is the
  // silent half of an allowlist: nothing fails, the data simply is not there when someone looks.
  // It is not personal, and meta.browser already carries the whole user-agent string.
  "os",
  "view",
  "page",
  "user",
]);

// `user` is allowed through but filtered down to its id. Faro's user object also carries `email`
// and `username` fields, and allowing the object wholesale would ship both. This is the one nested
// filter.
//
// Nothing in either SPA calls faro.api.setUser, so no user object arrives today and this filter is
// defensive rather than load-bearing. Whether browser telemetry should carry a user id at all is a
// personal-data decision nobody has taken, and it is recorded as owed in roadmap 0067 rather than
// settled here. Until it is, a Faro record joins to a backend span on nothing but a traceparent,
// which a fetch-derived span carries and an uncaught render error does not.
const PERMITTED_USER = new Set(["id"]);

const PERMITTED_PAYLOAD = new Set([
  "meta",
  "logs",
  "exceptions",
  "measurements",
  "traces",
  "events",
]);

const isPlainObject = (value: unknown): value is Record<string, unknown> =>
  value !== null && typeof value === "object" && !Array.isArray(value);

// Returns undefined for anything that is not a plain object, and every call site drops the key
// rather than keeping the value. An allowlist filters an object's keys, so a value of any other
// shape passes through it unfiltered: `{"meta":{"user":["leak@example.com"]}}` and
// `{"meta":[{"user":{"email":"..."}}]}` both used to arrive at the collector untouched, because
// the filter below never had an object to walk. The rule is that a field this file cannot filter
// is a field it does not forward.
const picked = (value: unknown, permitted: Set<string>): Record<string, unknown> | undefined => {
  if (!isPlainObject(value)) {
    return undefined;
  }
  const kept: Record<string, unknown> = {};
  for (const [key, held] of Object.entries(value)) {
    if (permitted.has(key)) {
      kept[key] = held;
    }
  }
  return kept;
};

const settled = (
  holder: Record<string, unknown>,
  key: string,
  value: Record<string, unknown> | undefined,
): void => {
  if (value === undefined) {
    delete holder[key];
    return;
  }
  holder[key] = value;
};

const HTTP_SCHEMES = new Set(["http:", "https:"]);

// Only a string that already looks like an http address is handed to the parser. Without this
// guard every string in the payload costs a thrown exception rather than a parse, which is more
// than twenty times the work: a 63 KB body of short non-URL strings, which passes MAX_BODY_BYTES
// and MAX_DEPTH comfortably, measured 49 to 54 ms of blocking CPU without the guard and under 2 ms
// with it. This endpoint is public and unauthenticated, so that is a cheap amplification to leave
// lying around next to two backstops added for exactly this reason.
//
// What the guard covers is a leading scheme, allowing the leading whitespace and C0 bytes the URL
// parser itself ignores, in either case. What it does not cover is a scheme mangled with a tab or
// a newline inside it, such as "ht\ttps://a.dev": the parser strips those characters and accepts
// the address, this guard does not, so such a string is forwarded verbatim. That is a caller
// keeping the query string of an address it wrote itself, not another person's data leaking, which
// is why it is left alone rather than met with a second normalisation pass over attacker input.
const HTTP_PREFIX = /^[\s\0-\x1f]*https?:/i;

// The first path segment, with a trailing /* when the path carried more. /c/platform becomes /c/*,
// /axonia/communities/x becomes /axonia/*, and /discover and / stay whole. A maintained table of
// prefixes would be a second place to forget one; collapsing by position cannot miss a route that
// did not exist when it was written.
//
// This is what keeps a credential out of telemetry rather than merely tidying an attribute. An
// invite link is /invite/<code> (frontend/src/cloud/features/hubs/domain/invite.ts), and that path
// reaches telemetry twice: as the name and route of this Worker's own span, and as a url a browser
// reports through the endpoint above. One helper serves both so the two cannot drift apart.
//
// Cardinality is reduced, not bounded. Any caller can mint an arbitrary one-segment path through
// the app-shell fallback, so /<anything> is still one value per string. That is fine for spans,
// which stand alone rather than accumulating into a series per value, and fatal if a metric is ever
// derived from the attribute.
//
// "Safe by construction for every path added tomorrow" holds only while no top-level /:handle route
// exists. A product that starts serving /gdevxy as a profile URL puts an identifier in the first
// segment, which is the one shape this cannot see, and that addition has to be met with a change
// here rather than assumed to be covered.
export const collapsedRoute = (pathname: string): string => {
  const segments = pathname.split("/").filter((segment) => segment !== "");
  const first = segments[0];
  if (first === undefined) {
    return "/";
  }
  return segments.length > 1 ? `/${first}/*` : `/${first}`;
};

// A query string can carry an invite token, a redemption code, or a signed URL parameter, and a
// path can carry the same thing: /invite/<code> is a working join link with no query at all.
// Stripping the query alone left that one intact, so the path is collapsed as well and only the
// origin plus the collapsed route survives.
//
// The cost is deliberate: /c/platform and /c/design become one row in Frontend Observability. That
// tool groups by route rather than by instance already, and for diagnosing an error the route is
// the dimension worth having.
//
// This is applied to every string in the payload rather than only to one sitting under a key
// spelled `url`. A key-name rule missed two shapes that arrive in practice: a `url` key holding an
// object with the address nested inside it, and Faro's `traces` entries, which are OTLP and put an
// address at {"key":"http.url","value":{"stringValue":"..."}} where no key is named url at all.
//
// The rule is asymmetric, and deliberately so. It strips a string that is entirely one address,
// which is the shape a URL field takes, and it leaves "Failed to fetch https://a.dev/x?token=X"
// alone, which is the shape an accidental leak takes. So this does not mean a token cannot reach
// Grafana inside a log line. Scanning within strings would be lossy and would put a regex over
// attacker-controlled text on this path, which is a worse trade than the gap it would close.
const strippedUrl = (value: string): string => {
  if (!HTTP_PREFIX.test(value)) {
    return value;
  }
  try {
    const url = new URL(value);
    return HTTP_SCHEMES.has(url.protocol)
      ? `${url.origin}${collapsedRoute(url.pathname)}`
      : value;
  } catch {
    return value;
  }
};

const walked = (value: unknown, depth: number): unknown => {
  if (typeof value === "string") {
    return strippedUrl(value);
  }
  if (value === null || typeof value !== "object") {
    return value;
  }
  if (depth >= MAX_DEPTH) {
    return null;
  }
  if (Array.isArray(value)) {
    return value.map((held) => walked(held, depth + 1));
  }
  const scrubbed: Record<string, unknown> = {};
  for (const [key, held] of Object.entries(value)) {
    scrubbed[key] = walked(held, depth + 1);
  }
  return scrubbed;
};

const scrubbedMeta = (value: unknown): Record<string, unknown> | undefined => {
  const meta = picked(value, PERMITTED_META);
  if (meta === undefined) {
    return undefined;
  }
  if (meta.user !== undefined) {
    settled(meta, "user", picked(meta.user, PERMITTED_USER));
  }
  return meta;
};

export const scrub = (payload: Record<string, unknown>): unknown => {
  const kept = picked(payload, PERMITTED_PAYLOAD) ?? {};
  if (kept.meta !== undefined) {
    settled(kept, "meta", scrubbedMeta(kept.meta));
  }
  return walked(kept, 0);
};

// Rebuilt from nothing rather than copied from the incoming request. Copying and deleting would
// leave every future Cloudflare-added identifying header forwarded by default; this way no header
// from the incoming request reaches Grafana unless this file names it, and CF-Connecting-IP in
// particular is never attached.
const collectorHeaders = (): Headers => new Headers({ "content-type": "application/json" });

const declaredLength = (request: Request): number => {
  const declared = Number(request.headers.get("content-length"));
  return Number.isFinite(declared) ? declared : 0;
};

// Null once the payload passes MAX_BODY_BYTES, which is decided on bytes read so far rather than
// on anything the caller declared. The stream is cancelled at that point instead of drained.
const readCapped = async (request: Request): Promise<string | null> => {
  if (request.body === null) {
    return "";
  }
  const reader = request.body.getReader();
  const decoder = new TextDecoder();
  let read = 0;
  let text = "";
  for (;;) {
    const { done, value } = await reader.read();
    if (done) {
      return text + decoder.decode();
    }
    read += value.byteLength;
    if (read > MAX_BODY_BYTES) {
      await reader.cancel();
      return null;
    }
    text += decoder.decode(value, { stream: true });
  }
};

// No CORS headers are set: the SPA is same-origin and needs none, and without them another origin's
// page cannot read the response.
//
// An Origin that names another site is refused outright, which closes browser-driven cross-origin
// abuse: a malicious page can otherwise post from a visitor's browser. A *missing* Origin is
// deliberately not refused. Gating on the header's presence would silently drop telemetry from
// every client that omits one, and an invisible collapse in coverage is the exact failure this
// same-origin design exists to avoid. So a determined non-browser client can still post here, and
// that is accepted on purpose: volume is the job of the rate limit below, not of this check.
//
// The expected origin is read from the request rather than written down, because index.ts has
// already redirected anything that is not https on the apex before route() is reached, and because
// wrangler.toml is meant to stay the only place a hostname appears.
const fromAnotherSite = (request: Request): boolean => {
  const origin = request.headers.get("Origin");
  return origin !== null && origin !== new URL(request.url).origin;
};

// Equal to the period of TELEMETRY_LIMITER in wrangler.toml. Faro waits this long before it retries.
const LIMIT_PERIOD_SECONDS = "60";

// Fails open: without the binding (tests, the dev server), without an address, or when the limiter
// itself fails, the payload is accepted.
const overLimit = async (request: Request, env: TelemetryEnv): Promise<boolean> => {
  const address = request.headers.get("CF-Connecting-IP");
  if (env.TELEMETRY_LIMITER === undefined || address === null) {
    return false;
  }
  try {
    const { success } = await env.TELEMETRY_LIMITER.limit({ key: address });
    return !success;
  } catch {
    return false;
  }
};

export const handleTelemetry = async (
  request: Request,
  env: TelemetryEnv,
  ctx: ExecutionContext,
): Promise<Response> => {
  if (request.method !== "POST") {
    return new Response(null, { status: 405 });
  }

  if (fromAnotherSite(request)) {
    return new Response(null, { status: 403 });
  }

  if (await overLimit(request, env)) {
    return new Response(null, { status: 429, headers: { "Retry-After": LIMIT_PERIOD_SECONDS } });
  }

  if (declaredLength(request) > MAX_BODY_BYTES) {
    return new Response(null, { status: 413 });
  }

  const body = await readCapped(request);
  if (body === null) {
    return new Response(null, { status: 413 });
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(body);
  } catch {
    // Refused rather than passed through. A payload this Worker cannot parse is a payload it
    // cannot scrub, and forwarding one would mean the allowlist holds only for well-formed input.
    return new Response(null, { status: 400 });
  }

  // The allowlist filters an object's keys, so a payload that is not an object passes through it
  // unfiltered. Faro posts an object; a string, a number or an array is refused, not waved through.
  if (!isPlainObject(parsed)) {
    return new Response(null, { status: 400 });
  }

  if (!env.FARO_COLLECTOR_URL) {
    return noContent();
  }

  ctx.waitUntil(
    fetch(env.FARO_COLLECTOR_URL, {
      method: "POST",
      headers: collectorHeaders(),
      body: JSON.stringify(scrub(parsed)),
    }).catch(() => undefined),
  );

  return noContent();
};

export interface WorkerSpan {
  name: string;
  route: string;
  // The hostname the request named. Required rather than optional, and for the same reason as
  // traceparent: without it the redirect spans are indistinguishable from the responses
  // they redirect to, since route and status alone are identical for www.axonia.dev/pricing and
  // axonia.dev/pricing. Only two hostnames exist, so this costs nothing.
  host: string;
  status: number;
  startedAtMs: number;
  endedAtMs: number;
  // The incoming W3C traceparent, or null when the caller sent none. Required rather than
  // optional so that a call site has to decide, since dropping it silently costs the browser-to-
  // backend spine that is most of the value of tracing the edge at all.
  traceparent: string | null;
  error?: string;
  // Which of the several causes behind one status this was, when the caller can tell them apart.
  // error.type answers what an alert rule matches on; this answers which runbook to open.
  failure?: string;
  // The identity provider's RFC 6749 error code beside a failure it caused, such as
  // `invalid_client` beside `token_refused`: which client setting to check.
  oauthError?: string;
}

const randomHex = (byteCount: number): string =>
  Array.from(crypto.getRandomValues(new Uint8Array(byteCount)), (byte) =>
    byte.toString(16).padStart(2, "0"),
  ).join("");

// The version-00 layout: two hex digits of version, a 32-digit trace id, a 16-digit parent span id,
// two hex digits of flags, lowercase throughout and nothing after. A higher version number is
// accepted as long as it arrives in that layout, which is what W3C trace-context asks of a
// version-00 implementation; ff is reserved and never valid. A future version that appends fields
// is refused, because continuing a trace whose id was read under guessed rules is worse than
// starting a fresh one: an id a collector rejects is dropped silently and looks exactly like no
// telemetry at all.
const TRACEPARENT = /^(?!ff)[\da-f]{2}-([\da-f]{32})-([\da-f]{16})-[\da-f]{2}$/;
const NO_TRACE = "0".repeat(32);
const NO_PARENT = "0".repeat(16);

interface TraceContext {
  traceId: string;
  parentSpanId: string;
}

const traceContext = (traceparent: string | null): TraceContext => {
  const matched = traceparent === null ? null : TRACEPARENT.exec(traceparent);
  const traceId = matched?.[1];
  const parentSpanId = matched?.[2];
  if (
    traceId === undefined ||
    parentSpanId === undefined ||
    traceId === NO_TRACE ||
    parentSpanId === NO_PARENT
  ) {
    return { traceId: randomHex(16), parentSpanId: "" };
  }
  return { traceId, parentSpanId };
};

// Nanoseconds since the epoch are far past the range a double holds exactly, so the last
// multiplication is done in BigInt. Rounding to microseconds first keeps the intermediate product
// inside that exact range, which a fractional millisecond reading would otherwise leave.
const unixNano = (milliseconds: number): string =>
  `${BigInt(Math.round(milliseconds * 1000)) * 1000n}`;

// Hand-rolled OTLP/JSON rather than a library: this is one span shape, and a dependency here would
// be a third-party package inside the request path of every page load on axonia.dev.
export const emitSpan = (span: WorkerSpan, env: TelemetryEnv, ctx: ExecutionContext): void => {
  if (!env.OTEL_ENDPOINT || !env.OTEL_AUTH) {
    return;
  }

  const { traceId, parentSpanId } = traceContext(span.traceparent);

  const payload = {
    resourceSpans: [
      {
        resource: {
          attributes: [
            { key: "service.name", value: { stringValue: "axonia-edge" } },
            { key: "deployment.environment", value: { stringValue: "production" } },
          ],
        },
        scopeSpans: [
          {
            spans: [
              {
                traceId,
                spanId: randomHex(8),
                ...(parentSpanId === "" ? {} : { parentSpanId }),
                name: span.name,
                kind: 2,
                startTimeUnixNano: unixNano(span.startedAtMs),
                endTimeUnixNano: unixNano(span.endedAtMs),
                attributes: [
                  { key: "http.route", value: { stringValue: span.route } },
                  { key: "server.address", value: { stringValue: span.host } },
                  { key: "http.response.status_code", value: { intValue: span.status } },
                  ...(span.error
                    ? [{ key: "error.type", value: { stringValue: span.error } }]
                    : []),
                  ...(span.failure
                    ? [{ key: "axonia.edge.failure", value: { stringValue: span.failure } }]
                    : []),
                  ...(span.oauthError
                    ? [{ key: "axonia.edge.oauth_error", value: { stringValue: span.oauthError } }]
                    : []),
                ],
                status: span.error ? { code: 2 } : { code: 1 },
              },
            ],
          },
        ],
      },
    ],
  };

  ctx.waitUntil(
    fetch(env.OTEL_ENDPOINT, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: env.OTEL_AUTH },
      body: JSON.stringify(payload),
    }).catch(() => undefined),
  );
};

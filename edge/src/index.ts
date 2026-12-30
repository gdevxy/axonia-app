import { handleAuth, IDENTITY_PROVIDER_UNREACHABLE, isAuthPath } from "./auth";
import { contentSecurityPolicy, type CspInput, MEDIA_POLICY } from "./csp";
import { CLIENT_IP_HEADER, EDGE_AUTH_HEADER, ORIGIN_ERROR, ORIGIN_UNREACHABLE } from "./edge-gate";
import { isMediaPath, serveMedia, withoutCredentials } from "./media";
import { readCookie, sessionCookieName } from "./sealed-cookie";
import { handleSsoTest, isSsoTestPath, type SsoTestEnv } from "./sso-test";
import { collapsedRoute, emitSpan, handleTelemetry, type TelemetryEnv } from "./telemetry";
import { THEME_SCRIPT_HASH } from "./theme-script";

const BACKEND_PATHS = [
  "/axonia",
  "/public",
  "/mcp",
  "/scim",
  "/oauth/token",
  "/oauth/revoke",
  "/.well-known/oauth-protected-resource",
  "/.well-known/oauth-authorization-server",
];

// Browser telemetry is answered here and is deliberately absent from BACKEND_PATHS: it never
// reaches Railway, so a burst of it cannot spend the origin's capacity, and the scrub in
// telemetry.ts is the only thing standing between an attacker-controlled payload and Grafana.
const TELEMETRY_PATH = "/telemetry";

// BACKEND_ORIGIN and EDGE_SHARED_SECRET are declared on SsoTestEnv rather than here: sso-test.ts
// reaches the origin itself for the sign-in test's verdict, so this Worker and the customer dev
// server have to supply them to handleSsoTest as well as to the proxy below.
interface Env extends TelemetryEnv, SsoTestEnv {
  ASSETS: { fetch: (request: Request) => Promise<Response> };
}

const isBackendPath = (pathname: string): boolean =>
  BACKEND_PATHS.some((prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`));

const BODYLESS_METHODS = new Set(["GET", "HEAD"]);

// duplex is not part of Cloudflare's RequestInit - workerd ignores it, and this only typechecks
// because the object is spread into the Request init, which bypasses excess-property checking.
// It is required by the Node test runtime (undici) whenever a stream body is set, which is why
// it is included here even though production workerd has no use for it.
const bodyInit = (request: Request): { body?: ReadableStream | null; duplex?: "half" } => {
  if (BODYLESS_METHODS.has(request.method)) {
    return {};
  }
  return { body: request.body, duplex: "half" };
};

// CF-Connecting-IP is the one address we can trust - Cloudflare's edge sets it from the TCP peer
// and overwrites anything the caller sent. What actually closes the forgery route is that
// `Headers.set` below replaces any existing value for these names rather than appending to it, so
// a caller-supplied X-Axonia-Client-Ip or X-Axonia-Edge-Auth never survives. The explicit deletes
// are defense-in-depth only, in case a future edit turns either `set` call into an `append`.
// The session cookie is the edge's alone and the backend reads no cookie, while Tomcat refuses a
// request whose headers pass 8 KiB: a sealed session beside a large token tips a long URL over.
const stamped = (request: Request, secret: string): Headers => {
  const headers = new Headers(request.headers);
  headers.delete("Cookie");
  headers.delete(CLIENT_IP_HEADER);
  headers.delete(EDGE_AUTH_HEADER);
  headers.set(CLIENT_IP_HEADER, request.headers.get("CF-Connecting-IP") ?? "");
  headers.set(EDGE_AUTH_HEADER, secret);
  return headers;
};

// Three different outages answer 502 here and each has a different runbook: a missing shared secret
// means every backend request fails permanently until `wrangler secret put`, an unreachable origin
// means wait or roll back, and a 502 the origin itself returned is a third thing again. Which one
// it was is returned beside the response so the handler below can name it in a span.
//
// Beside rather than on: an earlier version carried the cause in a header on the response, and a
// header is a channel the origin can also write. A Railway 502 that happened to echo one would
// have relabelled its own outage as a misconfigured edge, and sent whoever was paged to rotate a
// working secret while the origin stayed down. A second return value cannot be forged, needs no
// strip on the way out, and leaves no exit path to audit.
// ORIGIN_UNREACHABLE and ORIGIN_ERROR live in edge-gate.ts because auth.ts attributes with them
// too, and alert rules match on the exact strings.
const MISSING_SECRET = "missing_edge_secret";

// handleAuth and handleSsoTest answer their own 502 when OIDC_ISSUER, OIDC_CLIENT_SECRET,
// SESSION_COOKIE_KEY, SESSION_MAX_AGE_SECONDS, COOKIE_NAME_PREFIX, OIDC_SCOPES or OIDC_SESSION_END
// is missing or malformed, and handleSsoTest when it has nowhere to record a verdict - a fourth
// outage, and one that lives entirely in this Worker's own configuration rather than in Railway.
// Left unattributed it would fall through failureOf()'s default to ORIGIN_ERROR below, which would
// send whoever is paged for it to the backend's runbook instead of to `wrangler secret put`.
const AUTH_NOT_CONFIGURED = "auth_not_configured";

// Which outage an /auth/* answer was, if any. 502 is this Worker's own configuration, and 503 is an
// identity provider that could not be reached, for discovery or a renewal: a fifth outage, whose
// runbook is the provider's status rather than `wrangler secret put`.
const authFailureOf = (status: number): string | undefined => {
  if (status === 502) {
    return AUTH_NOT_CONFIGURED;
  }
  return status === 503 ? IDENTITY_PROVIDER_UNREACHABLE : undefined;
};

interface Routed {
  response: Response;
  // Spelled `| undefined` rather than left bare, so the common case can be passed straight through
  // as `{ response, failure }`; exactOptionalPropertyTypes refuses that on a bare optional.
  failure?: string | undefined;
  // The identity provider's RFC 6749 error code, when an /auth/* failure came with one.
  oauthError?: string | undefined;
}

interface Reported {
  failure: string | undefined;
  oauthError: string | undefined;
}

const badGateway = (detail: string, failure: string): Routed => ({
  response: new Response(
    JSON.stringify({ type: "about:blank", title: "Bad Gateway", status: 502, detail }),
    { status: 502, headers: { "content-type": "application/problem+json" } },
  ),
  failure,
});

// Indexability is an allowlist, never a per-route opt-out. Every response leaves this Worker
// carrying X-Robots-Tag: noindex unless its path is one of these, so a route added next year is
// excluded before anyone thinks about it, and publishing something is a deliberate edit here.
// /sitemap.xml is on the list for a mechanical reason rather than a philosophical one: Google
// reports a sitemap served with a noindex header as unreadable.
//
// /legal/imprint is deliberately absent: it renders a controller address that is still a
// placeholder, so it is withheld from the public surface until a real one exists. The checklist
// for publishing it lives in frontend/src/cloud/features/legal/domain/legal-pages.ts.
//
// This is a response header rather than a <meta name="robots"> tag because a meta tag injected
// by React is invisible to a crawler that does not run JavaScript, which is precisely the
// crawler being excluded. Only / is prerendered; every other route is JavaScript-rendered.
const INDEXABLE_PATHS = new Set([
  "/",
  "/robots.txt",
  "/sitemap.xml",
  "/legal/privacy",
  "/legal/terms",
  "/legal/security",
]);

// The icons the landing page declares, plus the one its structured data names as the
// Organization logo. These are not routes, so they are kept apart from the route allowlist
// above, but they must escape the noindex stamp for the same reason it exists: Google fetches a
// favicon with Googlebot-Image and drops one it is told not to index, which costs the logo
// beside every search result. That is what happened between 2026-07-30 and this list existing.
// The share card is deliberately absent: unfurlers ignore X-Robots-Tag, so it loses nothing.
const INDEXABLE_ICONS = new Set([
  "/favicon.ico",
  "/favicon.svg",
  "/favicon-180.png",
  "/favicon-192.png",
  "/favicon-512.png",
]);

const withRobotsPolicy = (response: Response, pathname: string): Response => {
  if (INDEXABLE_PATHS.has(pathname) || INDEXABLE_ICONS.has(pathname)) {
    return response;
  }
  const policed = new Response(response.body, response);
  policed.headers.set("X-Robots-Tag", "noindex");
  return policed;
};

// The Cloud edition's one outside origin: its Keycloak. Uploaded images are served from this origin
// (docs/adr/0053), so no media host is named. csp.ts says why each directive names what it does.
export const CLOUD_CSP_INPUT: CspInput = {
  themeScriptHash: THEME_SCRIPT_HASH,
  identityOrigin: "https://login.axonia.dev",
  mediaOrigin: null,
};

// One exit point for both stamps, so a response cannot leave this Worker having missed either.
const POLICY = contentSecurityPolicy(CLOUD_CSP_INPUT);

const SECURITY_POLICY_HEADER = "Content-Security-Policy";

// An image keeps the policy the backend sent with it; media.ts says why. One that arrives with
// none, such as this Worker's own 502, takes the image policy rather than the application's.
const withSecurityPolicy = (response: Response, pathname: string): Response => {
  const policed = new Response(response.body, response);
  if (!isMediaPath(pathname)) {
    policed.headers.set(SECURITY_POLICY_HEADER, POLICY);
  } else if (!policed.headers.has(SECURITY_POLICY_HEADER)) {
    policed.headers.set(SECURITY_POLICY_HEADER, MEDIA_POLICY);
  }
  return policed;
};

// The SPA shell is a second authored document so the prerendered index.html can be the landing
// page and nothing else. Cloudflare's asset server maps app.html to /app and redirects
// /app.html to it, so this asks for the extensionless path.
const SHELL_PATH = "/app";

// Only a navigation deserves the shell. A missing image or script stays a 404, or a typo in an
// asset URL becomes an HTML body with a 200 and every debugging session afterwards gets harder.
const isNavigation = (request: Request): boolean =>
  request.method === "GET" && (request.headers.get("Accept") ?? "").includes("text/html");

// Null rather than a caller-supplied fallback, because there are now two callers wanting two
// different things when app.html is absent: the deep-link branch below answers the asset server's
// own 404, and the front door answers the landing page.
const appShell = async (env: Env, url: URL): Promise<Response | null> => {
  const shell = await env.ASSETS.fetch(new Request(new URL(SHELL_PATH, url.origin)));
  return shell.status === 200
    ? new Response(shell.body, { status: 200, headers: shell.headers })
    : null;
};

const FRONT_DOOR = "/";

// Presence only - the cookie is never opened here. This decides which of two documents to paint,
// not what anybody is allowed to read, so a forged value buys an empty app shell and a redirect
// back to a real login. Opening it would mean a key import and an AES-GCM decrypt on the most
// requested path on the site, to learn something this branch does not act on.
//
// An unset COOKIE_NAME_PREFIX answers "no session" rather than matching `__Host--session`, which
// is the conservative direction: a misconfigured deployment serves the landing page it has always
// served instead of hiding the product's only advertised page behind an empty shell.
const hasSession = (request: Request, env: Env): boolean =>
  env.COOKIE_NAME_PREFIX !== "" &&
  readCookie(request, sessionCookieName(env.COOKIE_NAME_PREFIX)) !== undefined;

// One URL, two documents, so it must not be cached by anything between here and the member.
// "/" answers `public, max-age=0, must-revalidate` from the asset server and has been observed
// returning cf-cache-status: HIT; without this stamp, a cache holding one member's shell would
// hand it to an anonymous visitor, and a cache holding the landing page would hand it straight
// back to the member this branch exists to spare. Vary is belt to that braces: Cloudflare's own
// cache does not key on it, but this response passes through caches Cloudflare does not own.
const uncacheable = (response: Response): Response => {
  const policed = new Response(response.body, response);
  policed.headers.set("Cache-Control", "private, no-store");
  policed.headers.set("Vary", "Cookie");
  return policed;
};

// dist/index.html is the prerendered landing page - the whole pitch, in the first byte, by design.
// For a member who is already signed in that is the wrong document twice over: they watch the
// marketing page paint in full, then watch createRoot wipe it, then get redirected into the app.
// The frontend cannot prevent that, because the page is on screen before a line of its JavaScript
// has run; the only place the choice can be made is here, where the session cookie is visible.
//
// A crawler, an unfurler and a first-time visitor all arrive without the cookie and are answered
// exactly as they were before, which is what keeps "/" indexable and worth prerendering at all.
//
// A cookie whose sealed session has expired still lands here, so that member gets the shell and
// then the landing page once the renewal fails. That ends on the correct page, unlike today.
const frontDoorFor = async (
  request: Request,
  env: Env,
  url: URL,
): Promise<Response | null> => {
  if (url.pathname !== FRONT_DOOR || !isNavigation(request) || !hasSession(request, env)) {
    return null;
  }
  // A build that shipped no app.html falls through to the landing page rather than to an error,
  // on the one URL the product is advertised at.
  const shell = await appShell(env, url);
  return shell === null ? null : uncacheable(shell);
};

const route = async (
  request: Request,
  env: Env,
  url: URL,
  ctx: ExecutionContext,
): Promise<Routed> => {
  if (url.pathname === TELEMETRY_PATH) {
    return { response: await handleTelemetry(request, env, ctx) };
  }

  // Before the asset lookup, and before the backend: /auth/* is answered by this Worker
  // itself, because this Worker is the OAuth client. Nothing under it is ever proxied to Railway
  // and nothing under it is ever a static file, so a typo there must not fall through to the SPA
  // shell and render a signed-out app at a URL the member believes is signing them in.
  //
  // The sign-in test is checked first because its two routes sit under /auth/* too.
  if (isSsoTestPath(url.pathname)) {
    // The sign-in test's verdict call is the one thing under /auth/* that reaches the origin, and
    // its failure cannot show in the status: that route redirects the browser onward whether the
    // verdict landed or not. So handleSsoTest is handed somewhere to put it, and it arrives here on
    // the request's own span rather than as a second one.
    let attributed: string | undefined;
    const response = await handleSsoTest(
      request,
      {
        ...env,
        reportFailure: (failure: string): void => {
          attributed = failure;
        },
      },
      url,
    );
    return { response, failure: authFailureOf(response.status) ?? attributed };
  }

  if (isAuthPath(url.pathname)) {
    // handleAuth reports what its status cannot tell apart: a client the identity provider refuses
    // and a sign-in granted no refresh token answer 502 like a Worker missing its configuration,
    // and a renewal refused as invalid_client answers 401 like one member's spent grant. What it
    // reports is the runbook to open, so it wins over the status, with the provider's code beside.
    const reported: Reported = { failure: undefined, oauthError: undefined };
    const response = await handleAuth(
      request,
      {
        ...env,
        reportFailure: (failure, oauthError): void => {
          reported.failure = failure;
          reported.oauthError = oauthError;
        },
      },
      url,
    );
    return {
      response,
      failure: reported.failure ?? authFailureOf(response.status),
      oauthError: reported.oauthError,
    };
  }

  if (!isBackendPath(url.pathname)) {
    const frontDoor = await frontDoorFor(request, env, url);
    if (frontDoor !== null) {
      return { response: frontDoor };
    }
    const asset = await env.ASSETS.fetch(request);
    if (asset.status !== 404 || !isNavigation(request)) {
      return { response: asset };
    }
    return { response: (await appShell(env, url)) ?? asset };
  }

  if (!env.EDGE_SHARED_SECRET) {
    return badGateway("The edge is not configured: EDGE_SHARED_SECRET is missing.", MISSING_SECRET);
  }

  const backendUrl = new URL(url.pathname + url.search, env.BACKEND_ORIGIN);
  const headers = stamped(request, env.EDGE_SHARED_SECRET);
  const media = isMediaPath(url.pathname);
  const proxied = (): Promise<Response> =>
    fetch(
      new Request(backendUrl, {
        method: request.method,
        headers: media ? withoutCredentials(headers) : headers,
        redirect: "manual",
        ...bodyInit(request),
      }),
    );

  try {
    return { response: media ? await serveMedia(request, url, ctx, proxied) : await proxied() };
  } catch {
    return badGateway("The backend is unreachable.", ORIGIN_UNREACHABLE);
  }
};

// A year, and every subdomain. The subdomains were checked before this was widened to them:
// login, bo, cf and dev-local all answer HTTPS on a valid certificate, and Cloudflare issues one
// for a proxied record automatically, so a new subdomain inherits the guarantee rather than
// breaking under it. preload is deliberately not here - it hard-codes the domain into browser
// binaries and takes months to reverse, so it deserves its own decision, not a default.
const STRICT_TRANSPORT = "max-age=31536000; includeSubDomains";

const withStrictTransport = (response: Response, protocol: string): Response => {
  if (protocol !== "https:") {
    return response;
  }
  const policed = new Response(response.body, response);
  policed.headers.set("Strict-Transport-Security", STRICT_TRANSPORT);
  return policed;
};

// One exit point for all three stamps.
const withPolicies = (response: Response, url: URL): Response =>
  withStrictTransport(
    withSecurityPolicy(withRobotsPolicy(response, url.pathname), url.pathname),
    url.protocol,
  );

// The site answers on one origin and one only: HTTPS, no www. A www request cannot simply be
// served the same assets, because the identity provider registers redirect URIs and web origins
// for the apex alone (backend/keycloak/axonia-realm.json), so a sign-in started there dies at
// Keycloak, and the prerendered landing page names the apex in its canonical link and its
// sitemap. A cleartext request cannot be served at all: this Worker happily answered plain HTTP
// before, which put the SPA's tokens on the wire in the open.
//
// Every correction is made in a single 301, so the least protected request there is costs one
// round trip rather than two. It returns before the stamps: a redirect carries no body for a
// content security policy to protect, X-Robots-Tag would tell a crawler to drop the URL instead
// of following it to the canonical one, and a browser must ignore Strict-Transport-Security that
// arrives over cleartext regardless.
//
// Stripping the prefix rather than naming the apex keeps wrangler.toml's route table the only
// place a hostname is written down.
const WWW_PREFIX = "www.";

// Pages that no longer exist, and the one that now says what a reader came for. Links to them are out
// in the world, so each leads somewhere true rather than to a missing page. Corrected in the same hop
// as the origin.
const MOVED_PATHS = new Map([
  ["/pricing", "/"],
  ["/legal/refunds", "/legal/terms"],
]);

const canonicalRedirect = (url: URL): Response | null => {
  const canonical = new URL(url);
  canonical.protocol = "https:";
  if (canonical.hostname.startsWith(WWW_PREFIX)) {
    canonical.hostname = canonical.hostname.slice(WWW_PREFIX.length);
  }
  canonical.pathname = MOVED_PATHS.get(url.pathname) ?? url.pathname;
  return canonical.href === url.href ? null : Response.redirect(canonical.href, 301);
};

// The request, answered. The structure is exactly what used to sit inline in the handler below -
// canonicalRedirect() first, and everything else through route() and out via withPolicies() -
// named so that route()'s second return value has somewhere to travel. The redirect still returns
// before the stamps, and withPolicies() is still the single place all three are applied.
const answered = async (
  request: Request,
  env: Env,
  url: URL,
  ctx: ExecutionContext,
): Promise<Routed> => {
  const redirect = canonicalRedirect(url);
  if (redirect !== null) {
    return { response: redirect };
  }
  const routed = await route(request, env, url, ctx);
  return { ...routed, response: withPolicies(routed.response, url) };
};

// error.type is set for every 5xx, not only the one this Worker invents for itself. A 500 from the
// backend or a 503 from Railway under load would otherwise arrive as a healthy span, and an
// operator filtering on span status would see the Worker's own 502 and nothing else.
//
// 502 keeps the name bad_gateway because an alert rule reads that string verbatim and pages a
// phone: it is a wire value rather than wording to tidy. Every other 5xx carries its status code,
// which is what OpenTelemetry asks for and is bounded by the range itself. A 4xx is not an error
// here: a 404 for a mistyped asset is the Worker working.
const errorType = (status: number): string | undefined => {
  if (status < 500) {
    return undefined;
  }
  return status === 502 ? "bad_gateway" : `${status}`;
};

// Which outage a 502 was. badGateway() and the two auth branches above are the only places this
// file answers 502 on purpose, and all three attribute it through route()'s return value, so a 502
// that arrived unattributed came from the origin. Nothing the origin sends can change that reading,
// because the only channel carrying a cause is that return value, never a response header.
const failureOf = (status: number, attributed: string | undefined): string | undefined => {
  // An explicit attribution is kept whatever the status. It used to be reachable only alongside a
  // 502, and the sign-in test's verdict call broke that: it fails behind a 302, because the browser
  // is redirected onward either way, and dropping the attribution here would have left the one
  // failure with no other channel silently unreported.
  if (attributed !== undefined) {
    return attributed;
  }
  return status === 502 ? ORIGIN_ERROR : undefined;
};

// The wrap sits outside everything, so the status recorded is the status the caller was actually
// served and no exit escapes it: the canonical-origin redirect, every stamped response, and a
// throw that gets as far as the runtime. It reads the finished response and neither rebuilds nor
// edits it: answered() above holds the redirect and the stamps in the order they have always been
// in, so withPolicies() is still the single place all three are applied and the redirect still
// returns before them.
//
// The redirect is included on purpose. It is answered before route() runs and touches neither the
// asset binding nor the backend, so it is the one path that would otherwise leave no trace at all -
// and a canonicalisation bug presents as a redirect loop, which no caller can report usefully. That
// diagnosis needs the hostname, which is why server.address is on every span: without it a hop from
// www.axonia.dev/c/platform and the answer from axonia.dev/c/platform are the same span, and this would
// carry strictly less than a Cloudflare HTTP log rather than more. The hops do not share a trace: a
// browser navigation sends no traceparent, so each one starts its own.
//
// A redirect span always reports zero duration. Workers freeze Date.now() until the isolate
// performs I/O, and this path performs none, so both readings are the same instant. That is a
// property of the runtime rather than a measurement, and this decision deliberately created a
// population of spans that have it.
//
// Route and name both carry collapsedRoute(), never the raw path. The name is the field a trace
// view shows first, so collapsing only the attribute would still ship /invite/<code> to Grafana.
// The trade-offs, and the one shape the collapse cannot see, are recorded on the helper itself.
//
// telemetry.ts exports no emitLog, so the catch path records error.type and nothing more: the message and
// the stack survive only through the [observability] floor in wrangler.toml, and only because the
// rethrow reaches the runtime. Turning that block off would silently take the stacks with it.
export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    const routeTemplate = collapsedRoute(url.pathname);
    const startedAtMs = Date.now();

    // Telemetry is not allowed to be the reason a request fails. emitSpan builds a local object and
    // hands the network call to ctx.waitUntil, so a throw here is unlikely rather than impossible -
    // and one raised in the try below would be caught by its own catch and rethrown, turning a
    // response that had already been built into an error page.
    const recorded = (
      status: number,
      error: string | undefined,
      failure: string | undefined,
      oauthError: string | undefined,
    ): void => {
      try {
        emitSpan(
          {
            name: `${request.method} ${routeTemplate}`,
            route: routeTemplate,
            host: url.hostname,
            status,
            startedAtMs,
            endedAtMs: Date.now(),
            traceparent: request.headers.get("traceparent"),
            ...(error === undefined ? {} : { error }),
            ...(failure === undefined ? {} : { failure }),
            ...(oauthError === undefined ? {} : { oauthError }),
          },
          env,
          ctx,
        );
      } catch {
        // A span that cannot be emitted is not a reason to fail a request.
      }
    };

    try {
      const { response, failure, oauthError } = await answered(request, env, url, ctx);
      recorded(
        response.status,
        errorType(response.status),
        failureOf(response.status, failure),
        oauthError,
      );
      return response;
    } catch (error) {
      // 500 is what the runtime will answer with once this rethrow reaches it. The response is not
      // this Worker's to change here, and the rethrow leaves the failure exactly as it was. The
      // exception's own name is more use than the status errorType() would derive from it, and it
      // is the only thing about the failure the span carries.
      recorded(500, error instanceof Error ? error.name : "unknown", undefined, undefined);
      throw error;
    }
  },
};

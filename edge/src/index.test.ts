import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { contentSecurityPolicy } from "./csp";
import worker, { CLOUD_CSP_INPUT } from "./index";
import { keycloakDiscovery } from "./oidc-test-support";
import {
  oauthCookieName,
  seal,
  sealingKey,
  sessionCookieName,
} from "./sealed-cookie";
import { ssoTestCookieName } from "./sso-test";

const assets = vi.fn(async (request: Request): Promise<Response> => {
  const served: Record<string, string> = {
    "/": "landing",
    "/app": "shell",
    "/robots.txt": "robots",
    "/sitemap.xml": "sitemap",
    "/og-card.png": "card",
    "/favicon.ico": "ico",
    "/favicon.svg": "svg",
    "/favicon-180.png": "apple",
    "/favicon-192.png": "png192",
    "/favicon-512.png": "png512",
    "/legal/privacy": "privacy",
    "/legal/terms": "terms",
    "/legal/imprint": "imprint",
  };
  const body = served[new URL(request.url).pathname];
  return body === undefined
    ? new Response("not found", { status: 404 })
    : new Response(body, { status: 200 });
});

const env = {
  BACKEND_ORIGIN: "https://backend.internal",
  EDGE_SHARED_SECRET: "an-edge-secret",
  OIDC_ISSUER: "https://login.axonia.dev/realms/axonia",
  OIDC_CLIENT_ID: "axonia-frontend",
  OIDC_CLIENT_SECRET: "a-client-secret",
  SESSION_COOKIE_KEY: "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
  SESSION_MAX_AGE_SECONDS: "5184000",
  COOKIE_NAME_PREFIX: "axonia",
  OIDC_SCOPES: "openid profile email",
  OIDC_SESSION_END: "refresh-token-post" as const,
  FARO_COLLECTOR_URL: "https://faro.example/collect/abc",
  OTEL_ENDPOINT: "https://otlp.example/v1/traces",
  OTEL_AUTH: "Basic abc",
  ASSETS: { fetch: assets },
};

const ctx = { waitUntil: (promise: Promise<unknown>) => void promise } as ExecutionContext;

const navigation = (url: string): Request =>
  new Request(url, { headers: { Accept: "text/html,application/xhtml+xml" } });

function forwardedRequest(fetchSpy: { mock: { calls: unknown[][] } }): Request {
  const call = fetchSpy.mock.calls[0];
  if (!call) {
    throw new Error("expected fetch to have been called");
  }
  return call[0] as Request;
}

const fetchTarget = (made: unknown[]): string =>
  made[0] instanceof Request ? made[0].url : String(made[0]);

// A span leaves as a POST to OTEL_ENDPOINT, so it is picked out of the fetch calls by target
// rather than by position: the proxied backend call is made first and the span after it.
const emittedSpan = (fetchSpy: { mock: { calls: unknown[][] } }): Record<string, unknown> => {
  const call = fetchSpy.mock.calls.find((made) => fetchTarget(made).startsWith(env.OTEL_ENDPOINT));
  if (!call) {
    throw new Error("expected a span to have been emitted");
  }
  const payload = JSON.parse(String((call[1] as RequestInit).body)) as {
    resourceSpans: [{ scopeSpans: [{ spans: [Record<string, unknown>] }] }];
  };
  return payload.resourceSpans[0].scopeSpans[0].spans[0];
};

const spanAttributes = (fetchSpy: { mock: { calls: unknown[][] } }): unknown[] =>
  emittedSpan(fetchSpy).attributes as unknown[];

const spanKeys = (fetchSpy: { mock: { calls: unknown[][] } }): string[] =>
  (emittedSpan(fetchSpy).attributes as { key: string }[]).map(({ key }) => key);

// Every fetch other than emitting a span, by target. The assertions this replaced proved that
// nothing at all left the Worker; narrowing them to "did not reach the backend" would let a future
// edit call some other origin and stay green, and matching on a hostname literal would go
// vacuously true the day the fixture origin changed. Both are avoided by checking the whole set
// against the one endpoint that is allowed to appear in it.
const outboundBesidesSpans = (fetchSpy: { mock: { calls: unknown[][] } }): string[] =>
  fetchSpy.mock.calls
    .map(fetchTarget)
    .filter((target) => !target.startsWith(env.OTEL_ENDPOINT));

describe("edge worker", () => {
  // Every request now emits a span, and ctx.waitUntil(fetch(...)) evaluates fetch eagerly, so an
  // unstubbed suite would POST a span payload and a credential-shaped authorization header to
  // whatever otlp.example resolves to on every one of these cases. .example normally NXDOMAINs; a
  // resolver that wildcards NXDOMAIN does not, and the suite must not depend on which one is in
  // front of it.
  beforeEach(() => {
    assets.mockClear();
    const fetchStub = vi.spyOn(globalThis, "fetch");
    fetchStub.mockReset();
    fetchStub.mockResolvedValue(new Response(null, { status: 200 }));
  });

  it.each([
    "/axonia/communities",
    "/public/thing",
    "/mcp",
    "/scim/v2/Users",
    "/oauth/token",
    "/oauth/revoke",
    "/.well-known/oauth-protected-resource",
    "/.well-known/oauth-protected-resource/mcp",
    "/.well-known/oauth-authorization-server",
  ])(
    "proxies %s to the backend, preserving path and method",
    async (path) => {
      const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

      const response = await worker.fetch(new Request(`https://axonia.dev${path}`), env, ctx);

      const forwarded = forwardedRequest(fetchSpy);
      expect(new URL(forwarded.url).origin).toBe("https://backend.internal");
      expect(new URL(forwarded.url).pathname).toBe(path);
      expect(await response.text()).toBe("api");
      fetchSpy.mockRestore();
    },
  );

  it.each(["POST", "PUT", "PATCH", "DELETE"])(
    "forwards method, body and the Authorization header on a %s request",
    async (method) => {
      const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("created"));

      const request = new Request("https://axonia.dev/axonia/communities", {
        method,
        headers: { Authorization: "Bearer a-jwt-token" },
        body: JSON.stringify({ name: "new community" }),
      });

      await worker.fetch(request, env, ctx);

      const forwarded = forwardedRequest(fetchSpy);
      expect(forwarded.method).toBe(method);
      expect(forwarded.headers.get("Authorization")).toBe("Bearer a-jwt-token");
      expect(await forwarded.text()).toBe(JSON.stringify({ name: "new community" }));
      fetchSpy.mockRestore();
    },
  );

  it("forwards a GET request with no body", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("ok"));

    await worker.fetch(new Request("https://axonia.dev/axonia/communities"), env, ctx);

    const forwarded = forwardedRequest(fetchSpy);
    expect(forwarded.method).toBe("GET");
    expect(forwarded.body).toBeNull();
    fetchSpy.mockRestore();
  });

  it("serves the app shell for a client-routed path", async () => {
    const response = await worker.fetch(navigation("https://axonia.dev/communities"), env, ctx);
    expect(response.status).toBe(200);
    expect(await response.text()).toBe("shell");
  });

  it("serves the app shell for a route that merely starts with the same letters as a backend prefix", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const response = await worker.fetch(navigation("https://axonia.dev/publications"), env, ctx);

    expect(outboundBesidesSpans(fetchSpy)).toEqual([]);
    expect(await response.text()).toBe("shell");
    fetchSpy.mockRestore();
  });

  it("returns a 502 problem response instead of throwing when the backend is unreachable", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockRejectedValue(new Error("connect ECONNREFUSED"));

    const response = await worker.fetch(
      new Request("https://axonia.dev/axonia/communities"),
      env,
      ctx,
    );

    expect(response.status).toBe(502);
    expect(response.headers.get("content-type")).toBe("application/problem+json");
    const body = await response.json();
    expect(body).toMatchObject({ status: 502, title: "Bad Gateway" });
    fetchSpy.mockRestore();
  });

  it("stamps the Cloudflare-supplied client IP and proves itself to the backend", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

    await worker.fetch(
      new Request("https://axonia.dev/axonia/communities", {
        headers: { "CF-Connecting-IP": "203.0.113.7" },
      }),
      env,
      ctx,
    );

    const forwarded = forwardedRequest(fetchSpy);
    expect(forwarded.headers.get("X-Axonia-Client-Ip")).toBe("203.0.113.7");
    expect(forwarded.headers.get("X-Axonia-Edge-Auth")).toBe("an-edge-secret");
    fetchSpy.mockRestore();
  });

  it("strips a caller-supplied stamp before adding its own", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

    await worker.fetch(
      new Request("https://axonia.dev/axonia/communities", {
        headers: {
          "CF-Connecting-IP": "203.0.113.7",
          "X-Axonia-Client-Ip": "1.2.3.4",
          "X-Axonia-Edge-Auth": "a-guess",
        },
      }),
      env,
      ctx,
    );

    const forwarded = forwardedRequest(fetchSpy);
    expect(forwarded.headers.get("X-Axonia-Client-Ip")).toBe("203.0.113.7");
    expect(forwarded.headers.get("X-Axonia-Edge-Auth")).toBe("an-edge-secret");
    fetchSpy.mockRestore();
  });

  it("stamps an empty client IP rather than a forged one when Cloudflare supplied none", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

    await worker.fetch(
      new Request("https://axonia.dev/axonia/communities", {
        headers: { "X-Axonia-Client-Ip": "1.2.3.4", "X-Forwarded-For": "9.9.9.9" },
      }),
      env,
      ctx,
    );

    const forwarded = forwardedRequest(fetchSpy);
    expect(forwarded.headers.get("X-Axonia-Client-Ip")).toBe("");
    fetchSpy.mockRestore();
  });

  it("no longer passes the former payment webhook on", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const response = await worker.fetch(
      new Request("https://axonia.dev/paddle/webhooks", { method: "POST", body: "{}" }),
      env,
      ctx,
    );

    expect(outboundBesidesSpans(fetchSpy)).toEqual([]);
    expect(response.status).toBe(404);
    fetchSpy.mockRestore();
  });

  it("returns a 502 problem response when the edge shared secret is not configured", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const response = await worker.fetch(
      new Request("https://axonia.dev/axonia/communities"),
      { ...env, EDGE_SHARED_SECRET: "" },
      ctx,
    );

    expect(outboundBesidesSpans(fetchSpy)).toEqual([]);
    expect(response.status).toBe(502);
    expect(response.headers.get("content-type")).toBe("application/problem+json");
    const body = await response.json();
    expect(body).toMatchObject({ status: 502, title: "Bad Gateway" });
    fetchSpy.mockRestore();
  });

  describe("browser telemetry", () => {
    it("never proxies /telemetry to the backend", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(
        new Request("https://axonia.dev/telemetry", { method: "POST", body: "{}" }),
        env,
        ctx,
      );

      const targets = fetchSpy.mock.calls.map((call) => String(call[0]));
      expect(targets.some((target) => target.includes("railway"))).toBe(false);
      expect(targets.some((target) => target.includes("backend.internal"))).toBe(false);
      fetchSpy.mockRestore();
    });

    it("answers /telemetry itself rather than looking for an asset of that name", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      const response = await worker.fetch(
        new Request("https://axonia.dev/telemetry", { method: "POST", body: "{}" }),
        env,
        ctx,
      );

      expect(response.status).toBe(204);
      expect(assets).not.toHaveBeenCalled();
      fetchSpy.mockRestore();
    });

    it("stamps the telemetry response with the same policies as everything else", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      const response = await worker.fetch(
        new Request("https://axonia.dev/telemetry", { method: "POST", body: "{}" }),
        env,
        ctx,
      );

      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
      expect(response.headers.get("Content-Security-Policy")).toContain("default-src 'none'");
      expect(response.headers.get("Strict-Transport-Security")).toBe(
        "max-age=31536000; includeSubDomains",
      );
      fetchSpy.mockRestore();
    });
  });

  describe("crawl policy", () => {
    it.each(["/communities", "/invite/a-code", "/c/platform"])(
      "stamps %s with noindex, so nothing is indexable by forgetting to opt out",
      async (path) => {
        const response = await worker.fetch(new Request(`https://axonia.dev${path}`), env, ctx);
        expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
      },
    );

    it("stamps a backend response without altering its status or body", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response("api", { status: 201 }));

      const response = await worker.fetch(
      new Request("https://axonia.dev/axonia/communities"),
      env,
      ctx,
    );

      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
      expect(response.status).toBe(201);
      expect(await response.text()).toBe("api");
      fetchSpy.mockRestore();
    });

    it.each(["/", "/robots.txt", "/sitemap.xml"])("leaves %s indexable", async (path) => {
      const response = await worker.fetch(new Request(`https://axonia.dev${path}`), env, ctx);
      expect(response.headers.get("X-Robots-Tag")).toBeNull();
    });

    it("stamps /og-card.png with noindex now that run_worker_first closes the asset-server bypass", async () => {
      const response = await worker.fetch(new Request("https://axonia.dev/og-card.png"), env, ctx);
      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
    });

    // Google fetches a favicon with Googlebot-Image and will not show one it has been told not
    // to index, so a noindex here is the difference between a logo and a grey globe beside every
    // result. The icons are named individually rather than matched by extension, because the
    // allowlist only means something while adding to it is a deliberate edit.
    it.each([
      "/favicon.ico",
      "/favicon.svg",
      "/favicon-180.png",
      "/favicon-192.png",
      "/favicon-512.png",
    ])("leaves %s indexable, or Google shows no logo in search results", async (path) => {
      const response = await worker.fetch(new Request(`https://axonia.dev${path}`), env, ctx);
      expect(response.headers.get("X-Robots-Tag")).toBeNull();
    });

    it("still stamps an icon-shaped path nobody declared", async () => {
      const response = await worker.fetch(new Request("https://axonia.dev/favicon-16.png"), env, ctx);
      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
    });

    it("leaves /sitemap.xml indexable even though run_worker_first now routes it through the Worker", async () => {
      const response = await worker.fetch(new Request("https://axonia.dev/sitemap.xml"), env, ctx);
      expect(response.headers.get("X-Robots-Tag")).toBeNull();
    });

    it.each(["/legal/privacy", "/legal/terms", "/legal/security"])(
      "leaves %s indexable, because a trust surface nobody can find is not doing its job",
      async (path) => {
        const response = await worker.fetch(navigation(`https://axonia.dev${path}`), env, ctx);

        expect(response.headers.get("X-Robots-Tag")).toBeNull();
      },
    );

    // The imprint is the one legal document deliberately left out of the allowlist: it renders
    // CONTROLLER.address, which still carries the literal FILL IN BEFORE PUBLISHING placeholder,
    // so it must not be crawled, indexed or unfurled until a real address exists. Publishing it is
    // a checklist in frontend/src/cloud/features/legal/domain/legal-pages.ts, and this case is one of
    // its steps - it is not an oversight to be tidied away.
    it("stamps /legal/imprint with noindex, because its controller address is still a placeholder", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/legal/imprint"), env, ctx);

      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
    });

    it("still excludes a path that merely looks legal", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/legal"), env, ctx);

      expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
    });
  });

  describe("security policy", () => {
    it.each(["/", "/app", "/robots.txt", "/legal/privacy"])(
      "stamps the content security policy on the asset response for %s",
      async (path) => {
        const response = await worker.fetch(navigation(`https://axonia.dev${path}`), env, ctx);

        expect(response.headers.get("Content-Security-Policy")).toContain("default-src 'none'");
      },
    );

    it("stamps the content security policy on a proxied backend response", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

      const response = await worker.fetch(
      new Request("https://axonia.dev/axonia/communities"),
      env,
      ctx,
    );

      expect(response.headers.get("Content-Security-Policy")).toContain("frame-ancestors 'none'");
      fetchSpy.mockRestore();
    });

    describe("a served image", () => {
      const IMAGE =
        "https://axonia.dev/public/media/avatars/acme/3f2b8c1e-5d4a-4b6c-9e8f-0a1b2c3d4e5f.png";
      const stored = new Map<string, Response>();
      const image = (headers: Record<string, string> = {}): Response =>
        new Response("png", {
          status: 200,
          headers: {
            "Content-Type": "image/png",
            "Cache-Control": "public, max-age=31536000, s-maxage=86400, immutable",
            ...headers,
          },
        });

      beforeEach(() => {
        stored.clear();
        vi.stubGlobal("caches", {
          default: {
            match: async (key: Request) => stored.get(key.url)?.clone(),
            put: async (key: Request, response: Response) => void stored.set(key.url, response),
          },
        });
      });

      afterEach(() => {
        vi.unstubAllGlobals();
      });

      it("leaves a served image under its own sandbox policy, not the application's", async () => {
        const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async () => image());

        const response = await worker.fetch(new Request(IMAGE), env, ctx);

        expect(response.headers.get("Content-Security-Policy")).toBe("default-src 'none'; sandbox");
        expect(response.headers.get("X-Robots-Tag")).toBe("noindex");
        expect(response.headers.get("Strict-Transport-Security")).toContain("max-age=");
        fetchSpy.mockRestore();
      });

      it("hands the browser the policy the backend sent, untouched", async () => {
        const sent = "default-src 'none'; sandbox; frame-ancestors 'none'";
        const fetchSpy = vi
          .spyOn(globalThis, "fetch")
          .mockImplementation(async () => image({ "Content-Security-Policy": sent }));

        const response = await worker.fetch(new Request(IMAGE), env, ctx);

        expect(response.headers.get("Content-Security-Policy")).toBe(sent);
        fetchSpy.mockRestore();
      });

      it("still replaces a policy the backend sent on any other proxied path", async () => {
        const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(
          async () =>
            new Response("api", {
              headers: { "Content-Security-Policy": "default-src 'none'; sandbox" },
            }),
        );

        const response = await worker.fetch(
          new Request("https://axonia.dev/public/hubs/acme"),
          env,
          ctx,
        );

        expect(response.headers.get("Content-Security-Policy")).toBe(
          contentSecurityPolicy(CLOUD_CSP_INPUT),
        );
        fetchSpy.mockRestore();
      });

      it("keeps the image policy on the image answered from the edge cache", async () => {
        const fetchSpy = vi
          .spyOn(globalThis, "fetch")
          .mockImplementation(async () =>
            image({ "Content-Security-Policy": "default-src 'none'; sandbox" }),
          );

        await worker.fetch(new Request(IMAGE), env, ctx);
        const cached = await worker.fetch(new Request(`${IMAGE}?again=1`), env, ctx);

        expect(await cached.text()).toBe("png");
        expect(cached.headers.get("Content-Security-Policy")).toBe("default-src 'none'; sandbox");
        expect(cached.headers.get("X-Robots-Tag")).toBe("noindex");
        expect(outboundBesidesSpans(fetchSpy)).toHaveLength(1);
        fetchSpy.mockRestore();
      });

      it("puts a missing image under the image policy too, and asks again next time", async () => {
        const fetchSpy = vi
          .spyOn(globalThis, "fetch")
          .mockImplementation(async () => new Response(null, { status: 404 }));

        const first = await worker.fetch(new Request(IMAGE), env, ctx);
        await worker.fetch(new Request(IMAGE), env, ctx);

        expect(first.status).toBe(404);
        expect(first.headers.get("Content-Security-Policy")).toBe("default-src 'none'; sandbox");
        expect(outboundBesidesSpans(fetchSpy)).toHaveLength(2);
        fetchSpy.mockRestore();
      });

      it("asks the backend for an image without the caller's session or token", async () => {
        const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async () => image());

        await worker.fetch(
          new Request(IMAGE, {
            headers: {
              Cookie: "__Host-axonia-session=sealed",
              Authorization: "Bearer a-jwt-token",
              "CF-Connecting-IP": "203.0.113.7",
              "If-None-Match": '"a-tag"',
            },
          }),
          env,
          ctx,
        );

        const forwarded = forwardedRequest(fetchSpy);
        expect(forwarded.headers.has("Cookie")).toBe(false);
        expect(forwarded.headers.has("Authorization")).toBe(false);
        expect(forwarded.headers.get("X-Axonia-Edge-Auth")).toBe("an-edge-secret");
        expect(forwarded.headers.get("X-Axonia-Client-Ip")).toBe("203.0.113.7");
        expect(forwarded.headers.get("If-None-Match")).toBe('"a-tag"');
        fetchSpy.mockRestore();
      });

      it("still forwards the caller's token, but never a cookie, on every other proxied path", async () => {
        const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

        await worker.fetch(
          new Request("https://axonia.dev/public/hubs/acme", {
            headers: { Cookie: "a=b", Authorization: "Bearer a-jwt-token" },
          }),
          env,
          ctx,
        );

        const forwarded = forwardedRequest(fetchSpy);
        expect(forwarded.headers.has("Cookie")).toBe(false);
        expect(forwarded.headers.get("Authorization")).toBe("Bearer a-jwt-token");
        fetchSpy.mockRestore();
      });

      it("forwards a HEAD for an image as a HEAD, to the image's own address", async () => {
        const fetchSpy = vi
          .spyOn(globalThis, "fetch")
          .mockImplementation(async () => new Response(null, { status: 200 }));

        await worker.fetch(new Request(`${IMAGE}?x=1`, { method: "HEAD" }), env, ctx);

        const forwarded = forwardedRequest(fetchSpy);
        expect(forwarded.method).toBe("HEAD");
        expect(forwarded.url).toBe(
          "https://backend.internal/public/media/avatars/acme/3f2b8c1e-5d4a-4b6c-9e8f-0a1b2c3d4e5f.png?x=1",
        );
        fetchSpy.mockRestore();
      });

      it("answers 502 for an image when the backend is unreachable, like any proxied path", async () => {
        const fetchSpy = vi
          .spyOn(globalThis, "fetch")
          .mockRejectedValue(new TypeError("fetch failed"));

        const response = await worker.fetch(new Request(IMAGE), env, ctx);

        expect(response.status).toBe(502);
        expect(response.headers.get("content-type")).toBe("application/problem+json");
        fetchSpy.mockRestore();
      });
    });

    it("stamps the content security policy on a 404", async () => {
      const response = await worker.fetch(new Request("https://axonia.dev/nope.png"), env, ctx);

      expect(response.status).toBe(404);
      expect(response.headers.get("Content-Security-Policy")).toContain("default-src 'none'");
    });

    it("stamps the exact policy string, not a truncated or mangled one", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/"), env, ctx);

      expect(response.headers.get("Content-Security-Policy")).toBe(
        contentSecurityPolicy(CLOUD_CSP_INPUT),
      );
    });
  });

  describe("app shell fallback", () => {
    it("serves the prerendered landing page at the root, not the shell", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/"), env, ctx);
      expect(await response.text()).toBe("landing");
    });

    it("asks the asset binding for the extensionless path", async () => {
      // Cloudflare's asset server maps app.html to /app and redirects /app.html to it, so
      // asking for the file name would hand every deep link a 307 to a page nobody requested.
      await worker.fetch(navigation("https://axonia.dev/communities"), env, ctx);

      const paths = assets.mock.calls.map((call) => new URL((call[0] as Request).url).pathname);
      expect(paths).toContain("/app");
      expect(paths).not.toContain("/app.html");
    });

    it("lets a missing asset stay a 404 rather than answering it with HTML", async () => {
      const response = await worker.fetch(new Request("https://axonia.dev/missing.png"), env, ctx);
      expect(response.status).toBe(404);
      expect(await response.text()).toBe("not found");
    });

    it("serves the consent page from the app shell, not the backend", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");

      const response = await worker.fetch(
        navigation(
          "https://axonia.dev/oauth/authorize?response_type=code&client_id=https%3A%2F%2Fclaude.ai%2Fx",
        ),
        env,
        ctx,
      );

      expect(await response.text()).toBe("shell");
      expect(outboundBesidesSpans(fetchSpy)).toHaveLength(0);
      fetchSpy.mockRestore();
    });

    it("keeps unrelated well-known paths off the backend", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");

      await worker.fetch(new Request("https://axonia.dev/.well-known/security.txt"), env, ctx);

      expect(outboundBesidesSpans(fetchSpy)).toHaveLength(0);
      fetchSpy.mockRestore();
    });
  });

  // dist/index.html is the prerendered landing page: it carries the whole marketing pitch in its
  // first byte, so a member reloading the front door used to watch it paint in full before the
  // bundle had loaded, be wiped by createRoot, and only then be redirected into the app. No
  // frontend change can reach that - the page is on screen before any script runs - so the choice
  // of document is made here, where the session cookie is visible.
  describe("the front door, for a member who is already signed in", () => {
    const SESSION = "__Host-axonia-session";

    const signedIn = (url: string): Request =>
      new Request(url, {
        headers: { Accept: "text/html,application/xhtml+xml", Cookie: `${SESSION}=sealed` },
      });

    it("serves the app shell rather than the landing page", async () => {
      const response = await worker.fetch(signedIn("https://axonia.dev/"), env, ctx);

      expect(await response.text()).toBe("shell");
    });

    // The load-bearing half. "/" answers `public, max-age=0, must-revalidate` today and was
    // measured returning cf-cache-status: HIT, so the moment one URL serves two documents, a
    // cache between the member and this Worker is all it takes to hand somebody else's shell to
    // an anonymous visitor - or this member's shell back to them after they sign out.
    it("marks that answer uncacheable, because one URL now serves two documents", async () => {
      const response = await worker.fetch(signedIn("https://axonia.dev/"), env, ctx);

      expect(response.headers.get("Cache-Control")).toBe("private, no-store");
      expect(response.headers.get("Vary")).toBe("Cookie");
    });

    it("leaves the landing page exactly as it was for a visitor with no session", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/"), env, ctx);

      expect(await response.text()).toBe("landing");
      expect(response.headers.get("Cache-Control")).not.toBe("private, no-store");
    });

    // A crawler, an unfurler and a first-time visitor all arrive without the cookie, so none of
    // them can reach the shell. This is what keeps the pitch indexable.
    it("ignores a cookie that is not the session cookie", async () => {
      const request = new Request("https://axonia.dev/", {
        headers: { Accept: "text/html", Cookie: "axonia-theme=dark; __Host-axonia-oauth=pkce" },
      });

      const response = await worker.fetch(request, env, ctx);

      expect(await response.text()).toBe("landing");
    });

    // Only a navigation deserves a document. A scripted GET of "/" is asking for the file, and
    // answering it with a different one depending on who asks makes every debugging session
    // afterwards harder.
    it("does not switch documents for a request that is not a navigation", async () => {
      const request = new Request("https://axonia.dev/", {
        headers: { Cookie: `${SESSION}=sealed` },
      });

      const response = await worker.fetch(request, env, ctx);

      expect(await response.text()).toBe("landing");
    });

    // The front door is the only page that sends a member away from itself: the legal documents are
    // readable by anyone.
    it.each(["/legal/terms", "/legal/privacy"])("leaves %s alone", async (path) => {
      const response = await worker.fetch(signedIn(`https://axonia.dev${path}`), env, ctx);

      expect(await response.text()).not.toBe("shell");
    });

    // Fails towards the page that is always correct. A build that shipped no app.html, or a
    // deployment with COOKIE_NAME_PREFIX unset, degrades to exactly today's behaviour rather than
    // to an error page on the one URL the whole product is advertised at.
    it("falls back to the landing page when the shell is missing", async () => {
      assets.mockImplementationOnce(async (request: Request) =>
        new URL(request.url).pathname === "/app"
          ? new Response("gone", { status: 404 })
          : new Response("landing", { status: 200 }),
      );

      const response = await worker.fetch(signedIn("https://axonia.dev/"), env, ctx);

      expect(await response.text()).toBe("landing");
    });

    it("falls back to the landing page when no cookie name prefix is configured", async () => {
      const response = await worker.fetch(
        signedIn("https://axonia.dev/"),
        { ...env, COOKIE_NAME_PREFIX: "" },
        ctx,
      );

      expect(await response.text()).toBe("landing");
    });
  });

  describe("canonical origin", () => {
    it.each([
      ["https://www.axonia.dev/", "https://axonia.dev/"],
      ["https://www.axonia.dev/legal/security", "https://axonia.dev/legal/security"],
      ["https://www.axonia.dev/c/platform?tab=events", "https://axonia.dev/c/platform?tab=events"],
      ["https://www.axonia.dev/invite/a-code", "https://axonia.dev/invite/a-code"],
      ["http://axonia.dev/", "https://axonia.dev/"],
      ["http://axonia.dev/legal/terms", "https://axonia.dev/legal/terms"],
      // Both corrections in one hop. Chaining scheme and host as two 301s would cost a round trip
      // on the least protected request there is, and leak the path over cleartext a second time.
      ["http://www.axonia.dev/c/platform?ref=x", "https://axonia.dev/c/platform?ref=x"],
      ["https://axonia.dev/pricing", "https://axonia.dev/"],
      ["https://axonia.dev/legal/refunds?ref=x", "https://axonia.dev/legal/terms?ref=x"],
      ["http://www.axonia.dev/pricing", "https://axonia.dev/"],
    ])("redirects %s to %s permanently", async (from, to) => {
      const response = await worker.fetch(navigation(from), env, ctx);

      expect(response.status).toBe(301);
      expect(response.headers.get("Location")).toBe(to);
    });

    it("answers the www hostname without serving an asset or calling the backend", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(navigation("https://www.axonia.dev/axonia/communities"), env, ctx);

      expect(outboundBesidesSpans(fetchSpy)).toEqual([]);
      expect(assets).not.toHaveBeenCalled();
      fetchSpy.mockRestore();
    });

    // A redirect exists to hand the crawler the canonical URL. Stamping noindex on it would tell
    // that crawler to drop the www URL instead of following it, which is the one outcome that
    // stops the apex from inheriting the signals. The Search Console property is
    // domain-wide, so www is watched under the same roof.
    it("leaves the redirect unstamped, so a crawler follows it to the apex", async () => {
      const response = await worker.fetch(
        navigation("https://www.axonia.dev/communities"),
        env,
        ctx,
      );

      expect(response.headers.get("X-Robots-Tag")).toBeNull();
    });

    it("still serves the apex itself rather than redirecting it", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/"), env, ctx);

      expect(response.status).toBe(200);
      expect(await response.text()).toBe("landing");
    });
  });

  describe("transport security", () => {
    it.each(["/", "/app", "/communities", "/nope.png"])(
      "claims the whole domain for HTTPS on the response to %s",
      async (path) => {
        const response = await worker.fetch(navigation(`https://axonia.dev${path}`), env, ctx);

        expect(response.headers.get("Strict-Transport-Security")).toBe(
          "max-age=31536000; includeSubDomains",
        );
      },
    );

    it("claims it on a proxied backend response too", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("api"));

      const response = await worker.fetch(
      new Request("https://axonia.dev/axonia/communities"),
      env,
      ctx,
    );

      expect(response.headers.get("Strict-Transport-Security")).toBe(
        "max-age=31536000; includeSubDomains",
      );
      fetchSpy.mockRestore();
    });

    // A browser is required to ignore this header when it arrives over cleartext, because an
    // attacker who can rewrite the response can equally well forge the header. Sending it there
    // would be theatre, and the redirect above is what actually gets the visitor onto HTTPS.
    it("does not claim it over cleartext, where a browser must ignore it anyway", async () => {
      const response = await worker.fetch(navigation("http://axonia.dev/"), env, ctx);

      expect(response.status).toBe(301);
      expect(response.headers.get("Strict-Transport-Security")).toBeNull();
    });

    // preload is deliberately absent: it hard-codes the domain into browser binaries and takes
    // months to undo, so it is a decision to make on purpose rather than inherit from a default.
    it("does not ask to be preloaded", async () => {
      const response = await worker.fetch(navigation("https://axonia.dev/"), env, ctx);

      expect(response.headers.get("Strict-Transport-Security")).not.toContain("preload");
    });
  });

  describe("request spans", () => {
    it("emits an error span when the backend is unreachable", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");
      fetchSpy.mockRejectedValueOnce(new Error("connection refused"));
      fetchSpy.mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(new Request("https://axonia.dev/axonia/communities"), env, ctx);

      const otlpCall = fetchSpy.mock.calls.find((call) => String(call[0]).includes("otlp"));
      expect(otlpCall).toBeDefined();
      expect(String((otlpCall![1] as RequestInit).body)).toContain("bad_gateway");
      fetchSpy.mockRestore();
    });

    it("names the span by method and path, and records the status served", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(navigation("https://axonia.dev/communities"), env, ctx);

      expect(emittedSpan(fetchSpy)).toMatchObject({
        name: "GET /communities",
        status: { code: 1 },
      });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "http.route",
        value: { stringValue: "/communities" },
      });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "http.response.status_code",
        value: { intValue: 200 },
      });
      fetchSpy.mockRestore();
    });

    it("records a missing shared secret as a bad gateway, like any other 502", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(
        new Request("https://axonia.dev/axonia/communities"),
        { ...env, EDGE_SHARED_SECRET: "" },
        ctx,
      );

      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "error.type",
        value: { stringValue: "bad_gateway" },
      });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "missing_edge_secret" },
      });
      fetchSpy.mockRestore();
    });

    // A 502 from handleAuth is a fourth outage, distinct from the backend ones above: it lives in
    // this Worker's own Wrangler secrets, not in Railway. Left unattributed it would fall through
    // failureOf()'s default and read as origin_error, sending whoever is paged for it to the
    // backend's runbook instead of to `wrangler secret put`.
    it("attributes a misconfigured auth deployment apart from a backend origin error", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      const response = await worker.fetch(
        new Request("https://axonia.dev/auth/login"),
        { ...env, SESSION_COOKIE_KEY: "" },
        ctx,
      );

      expect(response.status).toBe(502);
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "auth_not_configured" },
      });
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.oauth_error");
      fetchSpy.mockRestore();
    });

    it("continues the trace the browser started rather than beginning a second one", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(
        new Request("https://axonia.dev/", {
          headers: {
            Accept: "text/html",
            traceparent: "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
          },
        }),
        env,
        ctx,
      );

      expect(emittedSpan(fetchSpy)).toMatchObject({
        traceId: "4bf92f3577b34da6a3ce929d0e0e4736",
        parentSpanId: "00f067aa0ba902b7",
      });
      fetchSpy.mockRestore();
    });

    // The redirect is answered before route() runs, so nothing else on that path leaves a record of
    // it. It is included deliberately: a canonicalisation bug is a redirect loop, and a loop that
    // emits no span is a loop nobody can see.
    it("records the redirect, which reaches neither asset nor backend", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(navigation("https://www.axonia.dev/c/platform"), env, ctx);

      expect(emittedSpan(fetchSpy)).toMatchObject({ name: "GET /c/*", status: { code: 1 } });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "http.response.status_code",
        value: { intValue: 301 },
      });
      // The hostname is what separates the redirect from the response it points at. Without it the
      // two carry the same route and the same everything else, and a redirect loop is invisible.
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "server.address",
        value: { stringValue: "www.axonia.dev" },
      });
      fetchSpy.mockRestore();
    });

    // The name is the field a trace view shows first, so collapsing only the route attribute would
    // still hand a reader a working join link. frontend/src/cloud/features/hubs/domain/invite.ts builds
    // that link from this exact path.
    it("collapses the path, so a join code reaches neither the name nor the route", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(navigation("https://axonia.dev/invite/a-secret-join-code"), env, ctx);

      const otlpCall = fetchSpy.mock.calls.find((call) =>
        fetchTarget(call).startsWith(env.OTEL_ENDPOINT),
      );
      expect(String((otlpCall![1] as RequestInit).body)).not.toContain("a-secret-join-code");
      expect(emittedSpan(fetchSpy)).toMatchObject({ name: "GET /invite/*" });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "http.route",
        value: { stringValue: "/invite/*" },
      });
      fetchSpy.mockRestore();
    });

    // Three outages answer 502 and each has a different runbook. error.type is what the alert rule
    // matches on and is the same for all three deliberately; this is what tells the responder
    // whether to run `wrangler secret put` or wait for Railway.
    it("names an unreachable origin apart from a misconfigured edge", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");
      fetchSpy.mockRejectedValueOnce(new Error("connection refused"));
      fetchSpy.mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(new Request("https://axonia.dev/axonia/communities"), env, ctx);

      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "origin_unreachable" },
      });
      fetchSpy.mockRestore();
    });

    it("names a 502 the origin returned itself apart from one this Worker invented", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");
      fetchSpy.mockResolvedValueOnce(new Response("upstream", { status: 502 }));
      fetchSpy.mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(new Request("https://axonia.dev/axonia/communities"), env, ctx);

      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "origin_error" },
      });
      fetchSpy.mockRestore();
    });

    // The cause is a return value from route(), not a header on the response, so an origin that
    // sends a header of that name cannot relabel its own outage. It could once: a Railway 502
    // echoing missing_edge_secret would have paged someone to rotate a working secret while the
    // origin stayed down.
    it("labels an origin 502 origin_error even when it echoes a failure header", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");
      fetchSpy.mockResolvedValueOnce(
        new Response("upstream", {
          status: 502,
          headers: { "X-Axonia-Edge-Failure": "missing_edge_secret" },
        }),
      );
      fetchSpy.mockResolvedValue(new Response(null, { status: 200 }));

      const response = await worker.fetch(
        new Request("https://axonia.dev/axonia/communities"),
        env,
        ctx,
      );

      expect(response.status).toBe(502);
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "origin_error" },
      });
      expect(JSON.stringify(spanAttributes(fetchSpy))).not.toContain("missing_edge_secret");
      fetchSpy.mockRestore();
    });

    // Without this an operator filtering on span status would see the Worker's own 502 and nothing
    // else, while a backend melting down under load answered 503 to every caller.
    it("marks a backend 5xx as an error, keeping bad_gateway for the 502", async () => {
      const fetchSpy = vi.spyOn(globalThis, "fetch");
      fetchSpy.mockResolvedValueOnce(new Response("overloaded", { status: 503 }));
      fetchSpy.mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(new Request("https://axonia.dev/axonia/communities"), env, ctx);

      expect(emittedSpan(fetchSpy)).toMatchObject({ status: { code: 2 } });
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "error.type",
        value: { stringValue: "503" },
      });
      fetchSpy.mockRestore();
    });

    it("leaves a 404 unmarked, because a mistyped asset is the Worker working", async () => {
      const fetchSpy = vi
        .spyOn(globalThis, "fetch")
        .mockResolvedValue(new Response(null, { status: 200 }));

      await worker.fetch(new Request("https://axonia.dev/missing.png"), env, ctx);

      expect(emittedSpan(fetchSpy)).toMatchObject({ status: { code: 1 } });
      expect(JSON.stringify(spanAttributes(fetchSpy))).not.toContain("error.type");
      fetchSpy.mockRestore();
    });

    // The 200 case below proves a telemetry failure cannot turn a served page into an error. This
    // proves the other half: when the request was already failing, the error that reaches the
    // runtime is the real one and not the telemetry one raised on top of it.
    it("rethrows the original failure rather than replacing it with a telemetry one", async () => {
      const failure = new Error("the asset binding is unavailable");
      assets.mockRejectedValueOnce(failure);
      const hostile = {
        waitUntil: () => {
          throw new Error("waitUntil is unavailable");
        },
      } as unknown as ExecutionContext;

      await expect(worker.fetch(navigation("https://axonia.dev/"), env, hostile)).rejects.toBe(
        failure,
      );
    });

    // Telemetry is not allowed to be the reason a request fails, so the emission is guarded rather
    // than trusted. Without the guard this response would be caught by the handler's own catch and
    // rethrown, and a page that had already been built would reach the visitor as an error.
    it("serves the response even when span emission throws", async () => {
      const hostile = {
        waitUntil: () => {
          throw new Error("waitUntil is unavailable");
        },
      } as unknown as ExecutionContext;

      const response = await worker.fetch(navigation("https://axonia.dev/"), env, hostile);

      expect(response.status).toBe(200);
      expect(await response.text()).toBe("landing");
    });
  });
});

describe("authentication routes", () => {
  // The realm answers discovery as Keycloak does, so the endpoints below are the ones it advertises.
  beforeEach(() => {
    vi.spyOn(globalThis, "fetch").mockImplementation(
      async (input) => keycloakDiscovery(input) ?? new Response(null, { status: 200 }),
    );
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("answers /auth/login itself rather than serving the SPA shell for it", async () => {
    // Cleared here rather than globally: this file's asset spy is shared by every test above and
    // deliberately not reset between them, so only a local clear makes "was not consulted" mean it.
    assets.mockClear();

    const response = await worker.fetch(navigation("https://axonia.dev/auth/login"), env, ctx);

    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toContain("login.axonia.dev");
    expect(assets).not.toHaveBeenCalled();
  });

  it("never proxies an /auth path to the backend", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    await worker.fetch(new Request("https://axonia.dev/auth/refresh", { method: "POST" }), env, ctx);

    const proxied = fetchSpy.mock.calls.filter((made) =>
      fetchTarget(made).startsWith(env.BACKEND_ORIGIN),
    );
    expect(proxied).toEqual([]);
    fetchSpy.mockRestore();
  });

  it("stamps an /auth response with the security policy like every other response", async () => {
    const response = await worker.fetch(navigation("https://axonia.dev/auth/login"), env, ctx);

    expect(response.headers.get("Content-Security-Policy")).toBe(
      contentSecurityPolicy(CLOUD_CSP_INPUT),
    );
  });

  // The sign-in test's verdict is the one call under /auth/* that reaches the origin, and it fails
  // behind a 302: the browser is redirected onward whether the verdict landed or not. handleAuth is
  // therefore handed somewhere to report it, and this is the test that the port is actually wired -
  // an unwired one is silent, which is the whole failure being closed here.
  it("attributes an origin that refused a sign-in test verdict, behind the redirect that hides it", async () => {
    const handoff = await seal(
      { state: "s", verifier: "v", returnTo: "/admin/sso", ticket: "axt_a", connectionId: "7" },
      await sealingKey(env.SESSION_COOKIE_KEY),
    );
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(
      async (...made: unknown[]) =>
        keycloakDiscovery(made[0]) ??
        (fetchTarget(made).includes("/test-result")
          ? new Response(null, { status: 401 })
          : new Response(JSON.stringify({ access_token: "a-token", expires_in: 300 }), {
              status: 200,
              headers: { "content-type": "application/json" },
            })),
    );

    const response = await worker.fetch(
      new Request("https://axonia.dev/auth/sso-test/callback?code=c&state=s", {
        headers: { Cookie: `${ssoTestCookieName(env.COOKIE_NAME_PREFIX)}=${handoff}` },
      }),
      env,
      ctx,
    );

    expect(response.status).toBe(302);
    expect(spanAttributes(fetchSpy)).toContainEqual({
      key: "axonia.edge.failure",
      value: { stringValue: "origin_error" },
    });
    fetchSpy.mockRestore();
  });

  // What handleAuth reports names the runbook, over what its status would: a refused client and a
  // sign-in granted no refresh token answer 502 as a Worker missing its configuration does, and a
  // renewal refused as invalid_client answers 401 as one member's spent grant does.
  describe("a failure the auth module reports", () => {
    const tokenEndpointAnswering = (status: number, body: Record<string, unknown>) =>
      vi.spyOn(globalThis, "fetch").mockImplementation(
        async (...made: unknown[]) =>
          keycloakDiscovery(made[0]) ??
          new Response(JSON.stringify(body), {
            status,
            headers: { "content-type": "application/json" },
          }),
      );

    const restartedCallback = async (): Promise<Response> => {
      const handoff = await seal(
        { state: "r.s", verifier: "v", returnTo: "/", scope: "openid" },
        await sealingKey(env.SESSION_COOKIE_KEY),
      );
      return worker.fetch(
        new Request("https://axonia.dev/auth/callback?code=c&state=r.s", {
          headers: { Cookie: `${oauthCookieName(env.COOKIE_NAME_PREFIX)}=${handoff}` },
        }),
        env,
        ctx,
      );
    };

    const spans = (fetchSpy: { mock: { calls: unknown[][] } }): unknown[][] =>
      fetchSpy.mock.calls.filter((made) => fetchTarget(made).startsWith(env.OTEL_ENDPOINT));

    it("puts a restarted sign-in whose code is refused on its span as token_refused, with the provider's code", async () => {
      const fetchSpy = tokenEndpointAnswering(401, { error: "invalid_client" });

      const response = await restartedCallback();

      expect(response.status).toBe(502);
      expect(spanAttributes(fetchSpy)).toEqual(
        expect.arrayContaining([
          { key: "axonia.edge.failure", value: { stringValue: "token_refused" } },
          { key: "axonia.edge.oauth_error", value: { stringValue: "invalid_client" } },
        ]),
      );
      expect(spans(fetchSpy)).toHaveLength(1);
    });

    // A junk code is the caller's input: no failure, no error.type, nothing for alert 3 to page on.
    it("leaves a restarted sign-in whose code is refused as invalid_grant off the span", async () => {
      const fetchSpy = tokenEndpointAnswering(400, { error: "invalid_grant" });

      const response = await restartedCallback();

      expect(response.status).toBe(400);
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.failure");
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.oauth_error");
      expect(spanKeys(fetchSpy)).not.toContain("error.type");
    });

    it("puts a restarted sign-in granted no refresh token on its span as no_refresh_token", async () => {
      const fetchSpy = tokenEndpointAnswering(200, { access_token: "a-token" });

      const response = await restartedCallback();

      expect(response.status).toBe(502);
      expect(spanAttributes(fetchSpy)).toContainEqual({
        key: "axonia.edge.failure",
        value: { stringValue: "no_refresh_token" },
      });
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.oauth_error");
    });

    it("puts a renewal refused as invalid_client on its 401 span as token_refused", async () => {
      const session = await seal(
        { rt: "a-refresh-token", scope: "openid" },
        await sealingKey(env.SESSION_COOKIE_KEY),
      );
      const fetchSpy = tokenEndpointAnswering(401, { error: "invalid_client" });

      const response = await worker.fetch(
        new Request("https://axonia.dev/auth/refresh", {
          method: "POST",
          headers: { Cookie: `${sessionCookieName(env.COOKIE_NAME_PREFIX)}=${session}` },
        }),
        env,
        ctx,
      );

      expect(response.status).toBe(401);
      expect(spanAttributes(fetchSpy)).toEqual(
        expect.arrayContaining([
          { key: "axonia.edge.failure", value: { stringValue: "token_refused" } },
          { key: "axonia.edge.oauth_error", value: { stringValue: "invalid_client" } },
        ]),
      );
    });

    it("leaves a renewal refused as one member's spent grant off the span", async () => {
      const session = await seal(
        { rt: "a-refresh-token", scope: "openid" },
        await sealingKey(env.SESSION_COOKIE_KEY),
      );
      const fetchSpy = tokenEndpointAnswering(400, { error: "invalid_grant" });

      const response = await worker.fetch(
        new Request("https://axonia.dev/auth/refresh", {
          method: "POST",
          headers: { Cookie: `${sessionCookieName(env.COOKIE_NAME_PREFIX)}=${session}` },
        }),
        env,
        ctx,
      );

      expect(response.status).toBe(401);
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.failure");
      expect(spanKeys(fetchSpy)).not.toContain("axonia.edge.oauth_error");
    });
  });

  // An identity provider that cannot be discovered is neither this Worker's configuration nor the
  // origin, so it carries a failure of its own and sends whoever is paged to the provider.
  it("attributes an identity provider that could not be reached", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async (...made: unknown[]) => {
      if (fetchTarget(made).endsWith("/.well-known/openid-configuration")) {
        throw new TypeError("fetch failed");
      }
      return new Response(null, { status: 200 });
    });

    const response = await worker.fetch(
      new Request("https://axonia.dev/auth/login"),
      { ...env, OIDC_ISSUER: "https://unreachable.example/realms/axonia" },
      ctx,
    );

    expect(response.status).toBe(503);
    expect(spanAttributes(fetchSpy)).toContainEqual({
      key: "axonia.edge.failure",
      value: { stringValue: "identity_provider_unreachable" },
    });
  });

  // The sign-in test answers its own "cannot record a verdict" 502, and it is the same outage the
  // auth module's own 502 is: this Worker's configuration, not the origin.
  it("attributes a sign-in test the edge cannot record as a misconfigured auth deployment", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await worker.fetch(
      new Request("https://axonia.dev/auth/sso-test?alias=acme&ticket=axt_a&connectionId=7"),
      { ...env, EDGE_SHARED_SECRET: "" },
      ctx,
    );

    expect(response.status).toBe(502);
    expect(spanAttributes(fetchSpy)).toContainEqual({
      key: "axonia.edge.failure",
      value: { stringValue: "auth_not_configured" },
    });
  });

  it("answers the sign-in test on this host, where the customer console runs it", async () => {
    const response = await worker.fetch(
      new Request("https://axonia.dev/auth/sso-test?alias=acme&ticket=axt_a&connectionId=7"),
      env,
      ctx,
    );

    expect(response.status).toBe(302);
    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.searchParams.get("kc_idp_hint")).toBe("acme");
  });
});

import { describe, expect, it, vi } from "vitest";

import { collapsedRoute, emitSpan, handleTelemetry } from "./telemetry";

const env = {
  FARO_COLLECTOR_URL: "https://faro.example/collect/abc",
  OTEL_ENDPOINT: "https://otlp.example/v1/traces",
  OTEL_AUTH: "Basic abc",
};

const ctx = { waitUntil: (promise: Promise<unknown>) => void promise } as ExecutionContext;

const post = (body: string, headers: Record<string, string> = {}): Request =>
  new Request("https://axonia.dev/telemetry", {
    method: "POST",
    body,
    headers: { "CF-Connecting-IP": "203.0.113.7", ...headers },
  });

// A body sent as a stream carries no content-length, which is what a browser fetch with a
// ReadableStream body and any plain HTTP/2 client produce. duplex is required by the Node test
// runtime whenever a stream body is set; workerd ignores it, as in index.ts.
const streamed = (body: string): Request =>
  new Request("https://axonia.dev/telemetry", {
    method: "POST",
    duplex: "half",
    body: new ReadableStream({
      start(controller: ReadableStreamDefaultController<Uint8Array>) {
        controller.enqueue(new TextEncoder().encode(body));
        controller.close();
      },
    }),
  } as RequestInit);

const forwardedBody = (fetchSpy: { mock: { calls: unknown[][] } }): string => {
  const call = fetchSpy.mock.calls[0];
  if (!call) {
    throw new Error("expected fetch to have been called");
  }
  return String((call[1] as RequestInit).body);
};

const span = (traceparent: string | null) => ({
  name: "GET /app",
  route: "/app",
  host: "axonia.dev",
  status: 200,
  startedAtMs: 1_756_000_000_000,
  endedAtMs: 1_756_000_000_012,
  traceparent,
});

const sentSpan = (fetchSpy: { mock: { calls: unknown[][] } }): Record<string, unknown> => {
  const call = fetchSpy.mock.calls[0];
  if (!call) {
    throw new Error("expected fetch to have been called");
  }
  const payload = JSON.parse(String((call[1] as RequestInit).body)) as {
    resourceSpans: [{ scopeSpans: [{ spans: [Record<string, unknown>] }] }];
  };
  return payload.resourceSpans[0].scopeSpans[0].spans[0];
};

describe("the telemetry rate limit", () => {
  const limitedTo = (limit: (options: { key: string }) => Promise<{ success: boolean }>) => ({
    ...env,
    TELEMETRY_LIMITER: { limit },
  });

  const collector = () => vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(null, { status: 202 }));

  it("answers 429 and forwards nothing once the client address is over its limit", async () => {
    const fetchSpy = collector();
    const limit = vi.fn().mockResolvedValue({ success: false });

    const response = await handleTelemetry(post("{}"), limitedTo(limit), ctx);

    expect(response.status).toBe(429);
    expect(response.headers.get("Retry-After")).toBe("60");
    expect(limit).toHaveBeenCalledExactlyOnceWith({ key: "203.0.113.7" });
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it("forwards a payload from an address within its limit", async () => {
    const fetchSpy = collector();

    const response = await handleTelemetry(post("{}"), limitedTo(() => Promise.resolve({ success: true })), ctx);

    expect(response.status).toBe(204);
    expect(fetchSpy).toHaveBeenCalledOnce();
  });

  it("forwards a payload when the limiter itself fails", async () => {
    const fetchSpy = collector();

    const response = await handleTelemetry(post("{}"), limitedTo(() => Promise.reject(new Error("limiter down"))), ctx);

    expect(response.status).toBe(204);
    expect(fetchSpy).toHaveBeenCalledOnce();
  });

  it("does not put callers without an address into one shared bucket", async () => {
    collector();
    const limit = vi.fn().mockResolvedValue({ success: false });

    const response = await handleTelemetry(streamed("{}"), limitedTo(limit), ctx);

    expect(response.status).toBe(204);
    expect(limit).not.toHaveBeenCalled();
  });
});

describe("handleTelemetry", () => {
  it("refuses anything that is not a POST", async () => {
    const response = await handleTelemetry(new Request("https://axonia.dev/telemetry"), env, ctx);

    expect(response.status).toBe(405);
  });

  it("refuses a body over the cap without forwarding it", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await handleTelemetry(post("x".repeat(200_000)), env, ctx);

    expect(response.status).toBe(413);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("refuses an oversized body on its declared length, before reading it", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");
    const request = new Request("https://axonia.dev/telemetry", {
      method: "POST",
      body: "{}",
      headers: { "content-length": "200000" },
    });

    const response = await handleTelemetry(request, env, ctx);

    expect(response.status).toBe(413);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("strips the query string from a reported url", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(
        JSON.stringify({
          meta: { page: { url: "https://axonia.dev/app?token=secret&invite=abc" } },
          logs: [],
        }),
      ),
      env,
      ctx,
    );

    const forwarded = String((fetchSpy.mock.calls[0]![1] as RequestInit).body);
    expect(forwarded).toContain("https://axonia.dev/app");
    expect(forwarded).not.toContain("token=secret");
    expect(forwarded).not.toContain("invite=abc");
    fetchSpy.mockRestore();
  });

  it("strips the query string from a url nested inside an array", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ events: [{ url: "https://axonia.dev/invite?code=secret" }] })),
      env,
      ctx,
    );

    const forwarded = String((fetchSpy.mock.calls[0]![1] as RequestInit).body);
    expect(forwarded).toContain("https://axonia.dev/invite");
    expect(forwarded).not.toContain("code=secret");
    fetchSpy.mockRestore();
  });

  // The query string was never the only place a secret lived: /invite/<code> is a working join
  // link with no query at all, and it arrives here from the browser as a reported url.
  it("collapses the path as well as the query, so no code reaches the collector", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(null));

    await handleTelemetry(
      post(
        JSON.stringify({
          meta: { page: { url: "https://axonia.dev/invite/a-secret-join-code" } },
        }),
      ),
      env,
      ctx,
    );

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).not.toContain("a-secret-join-code");
    expect(forwarded).toContain("https://axonia.dev/invite/*");
    fetchSpy.mockRestore();
  });

  it("keeps a single-segment path whole, which is what names the route view", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(null));

    await handleTelemetry(
      post(JSON.stringify({ meta: { page: { url: "https://axonia.dev/pricing?ref=x" } } })),
      env,
      ctx,
    );

    expect(forwardedBody(fetchSpy)).toContain("https://axonia.dev/pricing");
    fetchSpy.mockRestore();
  });

  // osMeta is a Faro default, so this arrives on every payload. It was being dropped, which is the
  // failure an allowlist makes invisible: nothing errors, the field is simply absent in Grafana.
  it("keeps the os meta the browser already sends", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(null));

    await handleTelemetry(
      post(JSON.stringify({ meta: { os: { name: "macOS", version: "26.6.0" } } })),
      env,
      ctx,
    );

    expect(forwardedBody(fetchSpy)).toContain("macOS");
    fetchSpy.mockRestore();
  });

  it("drops a payload field that is not on the allowlist", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(
        JSON.stringify({ meta: { user: { email: "someone@example.com", id: "u-1" } }, logs: [] }),
      ),
      env,
      ctx,
    );

    const forwarded = String((fetchSpy.mock.calls[0]![1] as RequestInit).body);
    expect(forwarded).not.toContain("someone@example.com");
    fetchSpy.mockRestore();
  });

  it("keeps the user id, so a session stays attributable to an account", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(
        JSON.stringify({
          meta: { user: { id: "u-1", username: "someone", attributes: { email: "a@b.c" } } },
        }),
      ),
      env,
      ctx,
    );

    const forwarded = String((fetchSpy.mock.calls[0]![1] as RequestInit).body);
    expect(forwarded).toContain("u-1");
    expect(forwarded).not.toContain("username");
    expect(forwarded).not.toContain("a@b.c");
    fetchSpy.mockRestore();
  });

  it("drops a top-level field that is not on the allowlist", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(JSON.stringify({ logs: [], smuggled: "a-bearer-token" })), env, ctx);

    const forwarded = String((fetchSpy.mock.calls[0]![1] as RequestInit).body);
    expect(forwarded).not.toContain("a-bearer-token");
    fetchSpy.mockRestore();
  });

  // Every one of these bypassed PERMITTED_META and PERMITTED_USER before the allowlist was made to
  // drop a key whose value is not a plain object: pick returned the value untouched, the nested
  // filter never ran, and the whole thing was written back. A third-party script, an extension or
  // an XSS on the SPA can post any of them to this public unauthenticated endpoint.
  it.each([
    ["an array", '{"meta":{"user":[{"email":"leak@example.com","username":"leaked"}]}}'],
    ["a string", '{"meta":{"user":"leak@example.com"}}'],
    ["a number", '{"meta":{"user":42}}'],
    ["null", '{"meta":{"user":null}}'],
  ])("drops meta.user when it arrives as %s rather than as an object", async (_case, payload) => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(payload), env, ctx);

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).not.toContain("leak@example.com");
    expect(forwarded).not.toContain("user");
    fetchSpy.mockRestore();
  });

  it.each([
    ["an array", '{"meta":[{"user":{"email":"leak@example.com"}},{"x":"a-bearer-token"}]}'],
    ["a string", '{"meta":"leak@example.com"}'],
  ])("drops meta itself when it arrives as %s rather than as an object", async (_case, payload) => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(payload), env, ctx);

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).not.toContain("leak@example.com");
    expect(forwarded).not.toContain("a-bearer-token");
    expect(forwarded).not.toContain("meta");
    fetchSpy.mockRestore();
  });

  // A key named url need not hold a string, and stopping the walk at the name left everything
  // underneath it unread.
  it.each([
    ["one level under a url key", '{"logs":[{"url":{"href":"https://a.dev/p?token=SECRET"}}]}'],
    ["two levels under it", '{"events":[{"url":{"in":{"url":"https://a.dev/p?token=SECRET"}}}]}'],
    // Faro's traces payload is OTLP, where a URL sits under a key spelled nothing like url.
    [
      "an OTLP attribute value",
      '{"traces":[{"key":"http.url","value":{"stringValue":"https://a.dev/p?token=SECRET"}}]}',
    ],
  ])("strips a query string carried %s", async (_case, payload) => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(payload), env, ctx);

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).toContain("https://a.dev/p");
    expect(forwarded).not.toContain("SECRET");
    fetchSpy.mockRestore();
  });

  it.each([
    ["an uppercase scheme", "HTTPS://a.dev/p?token=SECRET"],
    ["leading whitespace the parser ignores anyway", "  https://a.dev/p?token=SECRET"],
    ["a leading control byte", "\u0001https://a.dev/p?token=SECRET"],
  ])("still strips a query string behind %s", async (_case, address) => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(JSON.stringify({ logs: [address] })), env, ctx);

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).toContain("https://a.dev/p");
    expect(forwarded).not.toContain("SECRET");
    fetchSpy.mockRestore();
  });

  // Pinned rather than described. The URL parser strips tabs and newlines from inside its input,
  // so this address parses; the prefix guard that keeps a 63 KB body of non-URL strings off the
  // parser does not see a scheme here, and the string is forwarded whole. What survives is a
  // caller's own deliberately mangled address, not another person's data, which is why the guard
  // is not followed by a normalisation pass over attacker-controlled text.
  it("forwards a scheme mangled with a tab rather than normalising attacker input", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ logs: ["ht\ttps://a.dev/p?token=SELFOWNED"] })),
      env,
      ctx,
    );

    expect(forwardedBody(fetchSpy)).toContain("SELFOWNED");
    fetchSpy.mockRestore();
  });

  // The rule is asymmetric on purpose: a string that is entirely an address is stripped, a message
  // that merely contains one is not. This pins that gap so nobody reads the scrub as a promise
  // that a token cannot reach Grafana in a log line.
  it("leaves an address embedded in a message alone", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ logs: ["Failed to fetch https://a.dev/x?token=EMBEDDED"] })),
      env,
      ctx,
    );

    expect(forwardedBody(fetchSpy)).toContain("EMBEDDED");
    fetchSpy.mockRestore();
  });

  it("leaves an address on a scheme that is not http alone", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ logs: ["mailto:someone@example.com?subject=hi"] })),
      env,
      ctx,
    );

    expect(forwardedBody(fetchSpy)).toContain("mailto:someone@example.com?subject=hi");
    fetchSpy.mockRestore();
  });

  it("leaves a string that is not an http url alone", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ meta: { user: { id: "u-1" } }, logs: ["a plain message"] })),
      env,
      ctx,
    );

    const forwarded = forwardedBody(fetchSpy);
    expect(forwarded).toContain("a plain message");
    expect(forwarded).toContain("u-1");
    fetchSpy.mockRestore();
  });

  // Four kilobytes of brackets outruns the scrub's recursion long before it outruns JSON.parse.
  // Thrown from where the scrub is called, the overflow is synchronous: it escapes route and
  // withPolicies, and Cloudflare answers 1101 with none of the security stamps attached.
  it("answers a payload nested deeper than the walk can recurse", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));
    const deep = `{"logs":${"[".repeat(2000)}${"]".repeat(2000)}}`;

    const response = await handleTelemetry(post(deep), env, ctx);

    expect(response.status).toBe(204);
    expect(fetchSpy).toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  // Without a content-length there was nothing to check before the body was read, and the whole
  // payload was buffered into a 128 MB isolate bounded only by Cloudflare's 100 MB request limit.
  it("refuses an oversized body that arrives without a declared length", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");
    const request = streamed("x".repeat(200_000));
    expect(request.headers.get("content-length")).toBeNull();

    const response = await handleTelemetry(request, env, ctx);

    expect(response.status).toBe(413);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("accepts a streamed body that stays under the cap", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const response = await handleTelemetry(streamed(JSON.stringify({ logs: ["ok"] })), env, ctx);

    expect(response.status).toBe(204);
    expect(forwardedBody(fetchSpy)).toContain("ok");
    fetchSpy.mockRestore();
  });

  it("counts bytes not characters, so multi-byte content cannot exceed the cap", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");
    // Three bytes each, so 30k characters weigh 90k bytes against a 64k cap.
    const response = await handleTelemetry(streamed(`"${"\u4e2d".repeat(30_000)}"`), env, ctx);

    expect(response.status).toBe(413);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("refuses a request whose Origin names another site", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await handleTelemetry(
      post(JSON.stringify({ logs: [] }), { Origin: "https://evil.example" }),
      env,
      ctx,
    );

    expect(response.status).toBe(403);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("accepts a request from the site's own Origin", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const response = await handleTelemetry(
      post(JSON.stringify({ logs: [] }), { Origin: "https://axonia.dev" }),
      env,
      ctx,
    );

    expect(response.status).toBe(204);
    expect(fetchSpy).toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  // Refusing a missing Origin would silently drop telemetry from every client that omits one,
  // which is the same invisible coverage collapse this endpoint exists to avoid.
  it("accepts a request that carries no Origin at all", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    const request = post(JSON.stringify({ logs: [] }));
    expect(request.headers.get("Origin")).toBeNull();

    const response = await handleTelemetry(request, env, ctx);

    expect(response.status).toBe(204);
    expect(fetchSpy).toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("refuses a body that is not json rather than forwarding it blind", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await handleTelemetry(post("not json at all"), env, ctx);

    expect(response.status).toBe(400);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("refuses json that is not an object, which the allowlist cannot filter", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await handleTelemetry(post(JSON.stringify(["a-string"])), env, ctx);

    expect(response.status).toBe(400);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("never forwards the client address", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(JSON.stringify({ logs: [] })), env, ctx);

    const forwarded = fetchSpy.mock.calls[0]![1] as RequestInit;
    const headers = new Headers(forwarded.headers);
    expect(headers.get("CF-Connecting-IP")).toBeNull();
    expect(headers.get("X-Forwarded-For")).toBeNull();
    fetchSpy.mockRestore();
  });

  it("forwards nothing but the content type, excluding a new Cloudflare header", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(
      post(JSON.stringify({ logs: [] }), { cookie: "session=abc", authorization: "Bearer jwt" }),
      env,
      ctx,
    );

    const headers = new Headers((fetchSpy.mock.calls[0]![1] as RequestInit).headers);
    expect([...headers.keys()]).toEqual(["content-type"]);
    fetchSpy.mockRestore();
  });

  it("forwards to the Faro collector, not to the OTLP endpoint", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    await handleTelemetry(post(JSON.stringify({ logs: [] })), env, ctx);

    expect(fetchSpy.mock.calls[0]![0]).toBe("https://faro.example/collect/abc");
    fetchSpy.mockRestore();
  });

  it("drops the payload rather than failing when no collector is configured", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await handleTelemetry(
      post(JSON.stringify({ logs: [] })),
      { ...env, FARO_COLLECTOR_URL: "" },
      ctx,
    );

    expect(response.status).toBe(204);
    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("answers immediately rather than waiting on the collector", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(() => new Promise(() => {}));

    const response = await handleTelemetry(post(JSON.stringify({ logs: [] })), env, ctx);

    expect(response.status).toBe(204);
    fetchSpy.mockRestore();
  });

  it("survives a collector that is down, rather than surfacing its failure", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockRejectedValue(new Error("connect ECONNREFUSED"));
    const waited: Promise<unknown>[] = [];

    const response = await handleTelemetry(post(JSON.stringify({ logs: [] })), env, {
      waitUntil: (promise: Promise<unknown>) => void waited.push(promise),
    } as ExecutionContext);

    expect(response.status).toBe(204);
    await expect(Promise.all(waited)).resolves.toBeDefined();
    fetchSpy.mockRestore();
  });
});

describe("emitSpan", () => {
  it("sends OTLP/JSON to the OTLP endpoint with the configured credential", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    expect(fetchSpy.mock.calls[0]![0]).toBe("https://otlp.example/v1/traces");
    const headers = new Headers((fetchSpy.mock.calls[0]![1] as RequestInit).headers);
    expect(headers.get("authorization")).toBe("Basic abc");
    expect(headers.get("content-type")).toBe("application/json");
    fetchSpy.mockRestore();
  });

  it("stays silent when the OTLP endpoint is not configured", () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    emitSpan(span(null), { ...env, OTEL_ENDPOINT: "" }, ctx);
    emitSpan(span(null), { ...env, OTEL_AUTH: "" }, ctx);

    expect(fetchSpy).not.toHaveBeenCalled();
    fetchSpy.mockRestore();
  });

  it("carries ids of the width OTLP requires, which a collector silently drops otherwise", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    const emitted = sentSpan(fetchSpy);
    expect(emitted.traceId).toMatch(/^[\da-f]{32}$/);
    expect(emitted.spanId).toMatch(/^[\da-f]{16}$/);
    expect(emitted.parentSpanId).toBeUndefined();
    fetchSpy.mockRestore();
  });

  it("draws a fresh trace id on every span rather than reusing one", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);
    emitSpan(span(null), env, ctx);

    const first = sentSpan({ mock: { calls: [fetchSpy.mock.calls[0]!] } });
    const second = sentSpan({ mock: { calls: [fetchSpy.mock.calls[1]!] } });
    expect(first.traceId).not.toBe(second.traceId);
    expect(first.spanId).not.toBe(second.spanId);
    fetchSpy.mockRestore();
  });

  it("continues the trace the browser started, rather than beginning a second one", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(
      span("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"),
      env,
      ctx,
    );

    const emitted = sentSpan(fetchSpy);
    expect(emitted.traceId).toBe("4bf92f3577b34da6a3ce929d0e0e4736");
    expect(emitted.parentSpanId).toBe("00f067aa0ba902b7");
    expect(emitted.spanId).not.toBe("00f067aa0ba902b7");
    fetchSpy.mockRestore();
  });

  // An id a collector rejects is dropped silently, which looks exactly like no telemetry at all.
  // Every one of these must land on a fresh trace rather than on a broken id.
  it.each([
    ["a truncated trace id", "00-4bf92f3577b34da6-00f067aa0ba902b7-01"],
    ["a non-hex trace id", "00-zzf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"],
    ["an all-zero trace id", "00-00000000000000000000000000000000-00f067aa0ba902b7-01"],
    ["an all-zero parent span id", "00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01"],
    ["the reserved ff version", "ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"],
    ["an uppercase trace id", "00-4BF92F3577B34DA6A3CE929D0E0E4736-00f067aa0ba902b7-01"],
    ["a trailing field", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01-extra"],
    ["nothing resembling a header", "garbage"],
    ["an empty header", ""],
  ])("starts a fresh trace when the traceparent carries %s", (_case, traceparent) => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(traceparent), env, ctx);

    const emitted = sentSpan(fetchSpy);
    expect(emitted.traceId).toMatch(/^[\da-f]{32}$/);
    expect(emitted.traceId).not.toBe("4bf92f3577b34da6a3ce929d0e0e4736");
    expect(emitted.parentSpanId).toBeUndefined();
    fetchSpy.mockRestore();
  });

  it("reports timing in nanoseconds without losing digits to a float", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    const emitted = sentSpan(fetchSpy);
    expect(emitted.startTimeUnixNano).toBe("1756000000000000000");
    expect(emitted.endTimeUnixNano).toBe("1756000000012000000");
    fetchSpy.mockRestore();
  });

  it("marks a failed span as an error and names it", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan({ ...span(null), status: 502, error: "BadGateway" }, env, ctx);

    const emitted = sentSpan(fetchSpy);
    expect(emitted.status).toEqual({ code: 2 });
    expect(emitted.attributes).toContainEqual({
      key: "error.type",
      value: { stringValue: "BadGateway" },
    });
    expect(emitted.attributes).toContainEqual({
      key: "http.response.status_code",
      value: { intValue: 502 },
    });
    fetchSpy.mockRestore();
  });

  it("leaves a healthy span unmarked", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    const emitted = sentSpan(fetchSpy);
    expect(emitted.status).toEqual({ code: 1 });
    expect(JSON.stringify(emitted.attributes)).not.toContain("error.type");
    fetchSpy.mockRestore();
  });

  // Without it, a redirect from one hostname and the response from the hostname it redirects to
  // produce identical spans, since route and status alone cannot tell them apart.
  it("carries the hostname the request named", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    expect(sentSpan(fetchSpy).attributes).toContainEqual({
      key: "server.address",
      value: { stringValue: "axonia.dev" },
    });
    fetchSpy.mockRestore();
  });

  it("names which outage a 502 was, beside the error type an alert rule matches on", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(
      { ...span(null), status: 502, error: "bad_gateway", failure: "missing_edge_secret" },
      env,
      ctx,
    );

    const emitted = sentSpan(fetchSpy);
    expect(emitted.attributes).toContainEqual({
      key: "error.type",
      value: { stringValue: "bad_gateway" },
    });
    expect(emitted.attributes).toContainEqual({
      key: "axonia.edge.failure",
      value: { stringValue: "missing_edge_secret" },
    });
    fetchSpy.mockRestore();
  });

  it("omits the failure attribute entirely when there is nothing to distinguish", () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(new Response(null, { status: 200 }));

    emitSpan(span(null), env, ctx);

    expect(JSON.stringify(sentSpan(fetchSpy).attributes)).not.toContain("axonia.edge.failure");
    fetchSpy.mockRestore();
  });
});

describe("collapsedRoute", () => {
  it.each([
    ["/", "/"],
    ["/discover", "/discover"],
    ["/c/platform", "/c/*"],
    ["/axonia/communities/a-community-id", "/axonia/*"],
    ["/legal/privacy", "/legal/*"],
    ["/invite/a-secret-join-code", "/invite/*"],
  ])("collapses %s to %s", (pathname, expected) => {
    expect(collapsedRoute(pathname)).toBe(expected);
  });

  // The invite link is a credential: frontend/src/cloud/features/hubs/domain/invite.ts builds a join URL
  // from this exact path, so anyone reading it in a trace view can join the community.
  it("never lets an invite code through, whichever field it would have travelled in", () => {
    expect(collapsedRoute("/invite/a-secret-join-code")).not.toContain("a-secret-join-code");
  });

  // Not a nicety: a trailing slash would otherwise make /discover/ a second value for one route.
  it("treats a trailing slash as the same route", () => {
    expect(collapsedRoute("/discover/")).toBe("/discover");
  });
});

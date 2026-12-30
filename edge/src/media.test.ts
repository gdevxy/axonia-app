import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { MEDIA_POLICY } from "./csp";
import { isMediaPath, serveMedia, withoutCredentials } from "./media";

const stored = new Map<string, Response>();
const cache = {
  match: vi.fn(async (key: Request): Promise<Response | undefined> => stored.get(key.url)?.clone()),
  put: vi.fn(async (key: Request, response: Response): Promise<void> => {
    stored.set(key.url, response);
  }),
};
const pending: Promise<unknown>[] = [];
const ctx = {
  waitUntil: (promise: Promise<unknown>) => void pending.push(promise),
} as ExecutionContext;
const IMAGE =
  "https://axonia.dev/public/media/avatars/acme/3f2b8c1e-5d4a-4b6c-9e8f-0a1b2c3d4e5f.png";

const image = (headers: Record<string, string> = {}): Response =>
  new Response("png", {
    status: 200,
    headers: {
      "Cache-Control": "public, max-age=31536000, s-maxage=86400, immutable",
      ...headers,
    },
  });

const serve = (
  address: string,
  origin: () => Promise<Response>,
  init: RequestInit = {},
): Promise<Response> => serveMedia(new Request(address, init), new URL(address), ctx, origin);

const keyOf = (calls: unknown[][]): Request => {
  const call = calls[0];
  if (!call) {
    throw new Error("expected the cache to have been used");
  }
  return call[0] as Request;
};

describe("media at the edge", () => {
  beforeEach(() => {
    stored.clear();
    pending.length = 0;
    cache.match.mockClear();
    cache.put.mockClear();
    vi.stubGlobal("caches", { default: cache });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("recognises the media route and nothing beside it", () => {
    expect(isMediaPath("/public/media/avatars/a/b.png")).toBe(true);
    expect(isMediaPath("/public/media")).toBe(false);
    expect(isMediaPath("/public/mediation")).toBe(false);
    expect(isMediaPath("/public/hubs")).toBe(false);
    expect(isMediaPath("/axonia/public/media/avatars/a/b.png")).toBe(false);
  });

  it("asks the origin once and answers the second request from the cache", async () => {
    const origin = vi.fn(async () => image());

    const first = await serve(IMAGE, origin);
    const second = await serve(IMAGE, origin);

    expect(await first.text()).toBe("png");
    expect(await second.text()).toBe("png");
    expect(second.status).toBe(200);
    expect(origin).toHaveBeenCalledTimes(1);
  });

  it("keys the cache on the path alone, so a query string cannot force the origin", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin);
    await serve(`${IMAGE}?x=1`, origin);
    await serve(`${IMAGE}?x=2`, origin);

    expect(origin).toHaveBeenCalledTimes(1);
    expect(keyOf(cache.put.mock.calls).url).toBe(IMAGE);
  });

  it("keys one object once however its address is percent-encoded", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin);
    await serve(IMAGE.replace("avatars", "%61vatars"), origin);
    await serve(IMAGE.replace(".png", "%2Epng").replace("acme", "%61%63me"), origin);

    expect(origin).toHaveBeenCalledTimes(1);
  });

  it("never lets an encoded slash share a key with a real one", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin);
    await serve(IMAGE.replace("acme/", "acme%2F"), origin);

    expect(origin).toHaveBeenCalledTimes(2);
  });

  it("hands an address that cannot be decoded to the origin and stores nothing for it", async () => {
    const origin = vi.fn(async () => image());
    const malformed = IMAGE.replace("acme", "ac%zzme");

    const answer = await serve(malformed, origin);

    expect(answer.status).toBe(200);
    expect(cache.match).not.toHaveBeenCalled();
    expect(cache.put).not.toHaveBeenCalled();
  });

  it.each([206, 304, 404, 500, 502])("never stores a %i", async (status) => {
    const origin = vi.fn(async () => new Response(null, { status }));

    const answer = await serve(IMAGE, origin);

    expect(answer.status).toBe(status);
    expect(cache.put).not.toHaveBeenCalled();
  });

  it("asks the origin again after a 404, so an image uploaded a moment later is found", async () => {
    const origin = vi
      .fn<() => Promise<Response>>()
      .mockResolvedValueOnce(new Response(null, { status: 404 }))
      .mockResolvedValueOnce(image());

    const first = await serve(IMAGE, origin);
    const second = await serve(IMAGE, origin);

    expect(first.status).toBe(404);
    expect(second.status).toBe(200);
  });

  it("passes a HEAD straight to the origin", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin, { method: "HEAD" });

    expect(origin).toHaveBeenCalledTimes(1);
    expect(cache.match).not.toHaveBeenCalled();
    expect(cache.put).not.toHaveBeenCalled();
  });

  it("never answers a HEAD from an image a GET stored, nor stores its answer", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin);
    await serve(IMAGE, origin, { method: "HEAD" });

    expect(origin).toHaveBeenCalledTimes(2);
    expect(cache.put).toHaveBeenCalledTimes(1);
  });

  it("looks up and stores under a key that carries nothing of the caller", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin, {
      headers: {
        Cookie: "__Host-axonia-session=sealed",
        Authorization: "Bearer a-jwt-token",
        Range: "bytes=0-1",
        "If-None-Match": '"a-tag"',
      },
    });

    for (const key of [keyOf(cache.match.mock.calls), keyOf(cache.put.mock.calls)]) {
      expect(key.method).toBe("GET");
      expect([...key.headers.keys()]).toEqual([]);
    }
  });

  it("answers a signed-in caller and an anonymous one with the same stored image", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin, { headers: { Cookie: "__Host-axonia-session=sealed" } });
    const anonymous = await serve(IMAGE, origin);
    const other = await serve(IMAGE, origin, { headers: { Authorization: "Bearer another" } });

    expect(await anonymous.text()).toBe("png");
    expect(await other.text()).toBe("png");
    expect(origin).toHaveBeenCalledTimes(1);
  });

  it("answers a Range request with the whole stored image, as the backend does", async () => {
    const origin = vi.fn(async () => image());

    await serve(IMAGE, origin);
    const ranged = await serve(IMAGE, origin, { headers: { Range: "bytes=0-1" } });

    expect(ranged.status).toBe(200);
    expect(ranged.headers.has("Content-Range")).toBe(false);
    expect(await ranged.text()).toBe("png");
    expect(origin).toHaveBeenCalledTimes(1);
  });

  it("stores an image without a cookie the origin set, and still hands that cookie to its caller", async () => {
    const origin = vi.fn(async () => image({ "Set-Cookie": "JSESSIONID=one-caller; Path=/" }));

    const first = await serve(IMAGE, origin);
    const second = await serve(IMAGE, origin);

    expect(first.headers.get("Set-Cookie")).toBe("JSESSIONID=one-caller; Path=/");
    expect(second.headers.has("Set-Cookie")).toBe(false);
    expect(await second.text()).toBe("png");
    expect(origin).toHaveBeenCalledTimes(1);
  });

  it("keeps the rest of what the origin said on the stored image", async () => {
    const origin = vi.fn(async () =>
      image({
        "Content-Type": "image/png",
        "Content-Security-Policy": MEDIA_POLICY,
        "X-Content-Type-Options": "nosniff",
        ETag: '"a-tag"',
        Vary: "Origin",
      }),
    );

    await serve(IMAGE, origin);
    const second = await serve(IMAGE, origin);

    expect(second.headers.get("Content-Type")).toBe("image/png");
    expect(second.headers.get("Content-Security-Policy")).toBe(MEDIA_POLICY);
    expect(second.headers.get("X-Content-Type-Options")).toBe("nosniff");
    expect(second.headers.get("ETag")).toBe('"a-tag"');
    expect(second.headers.get("Cache-Control")).toBe(
      "public, max-age=31536000, s-maxage=86400, immutable",
    );
  });

  it.each(["*", "Origin, *"])("never stores an answer that varies on %s", async (vary) => {
    const origin = vi.fn(async () => image({ Vary: vary }));

    const answer = await serve(IMAGE, origin);

    expect(answer.status).toBe(200);
    expect(cache.put).not.toHaveBeenCalled();
  });

  it.each([
    "private, max-age=60",
    "no-store",
    "public, no-store",
    "public, no-cache",
    "max-age=60",
    "public=x, max-age=60",
  ])("never stores an answer the origin did not declare public, here %s", async (cacheControl) => {
    const origin = vi.fn(async () => image({ "Cache-Control": cacheControl }));

    const answer = await serve(IMAGE, origin);

    expect(answer.status).toBe(200);
    expect(cache.put).not.toHaveBeenCalled();
  });

  it("never stores an answer that says nothing about caching", async () => {
    const origin = vi.fn(async () => new Response("png", { status: 200 }));

    await serve(IMAGE, origin);

    expect(cache.put).not.toHaveBeenCalled();
  });

  it("serves the image from the origin when the cache cannot be read", async () => {
    cache.match.mockRejectedValueOnce(new Error("cache unavailable"));
    const origin = vi.fn(async () => image());

    const answer = await serve(IMAGE, origin);

    expect(await answer.text()).toBe("png");
  });

  it("serves the image when the cache cannot be written", async () => {
    cache.put.mockRejectedValueOnce(new Error("cache unavailable"));
    const origin = vi.fn(async () => image());

    const answer = await serve(IMAGE, origin);

    expect(await answer.text()).toBe("png");
    await expect(Promise.all(pending)).resolves.toBeDefined();
  });

  it("lets an unreachable origin surface to the caller's own handling", async () => {
    const origin = vi.fn(async (): Promise<Response> => {
      throw new TypeError("fetch failed");
    });

    await expect(serve(IMAGE, origin)).rejects.toThrow("fetch failed");
  });

  it("takes the caller's credentials off a request, and nothing else", () => {
    const headers = withoutCredentials(
      new Headers({
        Cookie: "__Host-axonia-session=sealed",
        Authorization: "Bearer a-jwt-token",
        "If-None-Match": '"a-tag"',
        "X-Axonia-Client-Ip": "203.0.113.7",
      }),
    );

    expect(headers.has("Cookie")).toBe(false);
    expect(headers.has("Authorization")).toBe(false);
    expect(headers.get("If-None-Match")).toBe('"a-tag"');
    expect(headers.get("X-Axonia-Client-Ip")).toBe("203.0.113.7");
  });
});

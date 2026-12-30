// Uploaded images, served by the backend at /public/media/<key> (docs/adr/0053). Three things
// differ from every other proxied path.
//
// The policy: an image is not an application document. The backend answers it under
// `default-src 'none'; sandbox`, so a file that turned out to be markup could do nothing, and this
// Worker's own stamp would replace that with the application's policy. index.ts leaves the
// backend's header alone here, and stamps csp.ts's MEDIA_POLICY only on an answer that carries none.
//
// The cache: a key never changes what it names, so the answer is stored here and the origin is
// asked once per image per Cloudflare location per day (the backend's s-maxage). Whether Cloudflare
// would cache a Worker's subrequest on its own depends on zone rules nobody can read from this
// repository, so it is done explicitly.
//
// The credentials: the route is public by decision (backend ADR-0005), so the origin is asked
// without the caller's cookie or token. What is stored then cannot be one caller's variant, and the
// cache key carries no header at all, so a signed-in caller and an anonymous one share one entry.
const MEDIA_PATH_PREFIX = "/public/media/";

export const isMediaPath = (pathname: string): boolean => pathname.startsWith(MEDIA_PATH_PREFIX);

export const withoutCredentials = (headers: Headers): Headers => {
  const anonymous = new Headers(headers);
  anonymous.delete("Cookie");
  anonymous.delete("Authorization");
  return anonymous;
};

// The query string is dropped and each segment is decoded and encoded again, or `?x=1`, `?x=2` and
// `%61vatars` for `avatars` would each reach the origin for the same object. An encoded slash stays
// encoded, so it never shares a key with a real one. Null for a path that cannot be decoded: the
// origin refuses it, and nothing is stored for it.
const cacheKey = (url: URL): Request | null => {
  try {
    const path = url.pathname
      .split("/")
      .map((segment) => encodeURIComponent(decodeURIComponent(segment)))
      .join("/");
    return new Request(url.origin + path);
  } catch {
    return null;
  }
};

const directives = (header: string | null): string[] =>
  (header ?? "").split(",").map((directive) => directive.trim().toLowerCase());

// Only a whole image the origin itself declared public. A 404 for an image uploaded a moment ago
// must not outlive the moment, and a 206 is a part of one. `Vary: *` is refused by the Cache API
// with a throw, so it is refused here first.
const isStorable = (response: Response): boolean => {
  const cacheControl = directives(response.headers.get("Cache-Control"));
  return (
    response.status === 200 &&
    cacheControl.includes("public") &&
    !cacheControl.some((directive) => /^(private|no-store|no-cache)\b/.test(directive)) &&
    !directives(response.headers.get("Vary")).includes("*")
  );
};

// Cloudflare never stores a response that sets a cookie, and a cookie is one caller's: the stored
// copy goes without it, and the caller the origin answered still receives it.
const storedCopy = (response: Response): Response => {
  const copy = new Response(response.body, response);
  copy.headers.delete("Set-Cookie");
  return copy;
};

// The cache is a saving, never a dependency: one that cannot be read is a miss.
const cached = async (key: Request): Promise<Response | undefined> => {
  try {
    return await caches.default.match(key);
  } catch {
    return undefined;
  }
};

// The key carries no header of the caller's, so a Range or a conditional request is answered from
// the cache with the whole image and a 200, which is what the backend answers a Range with too.
// A HEAD always reaches the origin, where it costs one length call to the store and no read.
export const serveMedia = async (
  request: Request,
  url: URL,
  ctx: ExecutionContext,
  origin: () => Promise<Response>,
): Promise<Response> => {
  const key = request.method === "GET" ? cacheKey(url) : null;
  if (key === null) {
    return origin();
  }
  const hit = await cached(key);
  if (hit !== undefined) {
    return hit;
  }
  const response = await origin();
  if (isStorable(response)) {
    ctx.waitUntil(caches.default.put(key, storedCopy(response.clone())).catch(() => undefined));
  }
  return response;
};

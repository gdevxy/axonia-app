import { afterEach, describe, expect, it, vi } from "vitest";

import { stubFetchJson, urlOf } from "@/test/fetch";

import { httpRingGateway } from "./http-ring-gateway";

function requestOf(spy: ReturnType<typeof stubFetchJson>) {
  const [input, init] = spy.mock.calls[0]!;
  return { url: urlOf(input), init, headers: new Headers(init?.headers) };
}

describe("httpRingGateway", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it.each(["GOLD", null] as const)(
    "reads the caller's own ring, %s",
    async (ring) => {
      const spy = stubFetchJson({ ring });

      const actual = await httpRingGateway.ownRing();

      expect(actual).toBe(ring);
      expect(requestOf(spy).url).toMatch(/\/axonia\/me\/ring$/);
    },
  );

  it("puts a ring on with a single Content-Type", async () => {
    const spy = stubFetchJson(null, 204);

    await httpRingGateway.wearRing("VIOLET");

    const { url, init, headers } = requestOf(spy);
    expect(url).toMatch(/\/axonia\/me\/ring$/);
    expect(init?.method).toBe("PUT");
    expect(init?.body).toBe(JSON.stringify({ ring: "VIOLET" }));
    expect(headers.get("content-type")).toBe("application/json");
  });

  it("takes a ring off with no body", async () => {
    const spy = stubFetchJson(null, 204);

    await httpRingGateway.wearRing(null);

    const { url, init } = requestOf(spy);
    expect(url).toMatch(/\/axonia\/me\/ring$/);
    expect(init?.method).toBe("DELETE");
    expect(init?.body).toBeUndefined();
  });

  it("resolves a page's worth of rings in one request", async () => {
    const worn = [
      { subject: "alice", ring: "TEAL" },
      { subject: "bob", ring: "GOLD" },
    ];
    const spy = stubFetchJson(worn);

    const actual = await httpRingGateway.resolveRings(["alice", "bob"]);

    expect(spy).toHaveBeenCalledOnce();
    expect(requestOf(spy).url).toContain("/axonia/rings?ids=alice,bob");
    expect(actual).toEqual(worn);
  });

  it("escapes an id rather than letting it change the query it is sent in", async () => {
    const spy = stubFetchJson([]);

    await httpRingGateway.resolveRings(["a&ids=b"]);

    expect(requestOf(spy).url).toContain("a%26ids%3Db");
  });

  it("refuses a ring the catalogue does not name", async () => {
    stubFetchJson([{ subject: "alice", ring: "CHARTREUSE" }]);

    await expect(httpRingGateway.resolveRings(["alice"])).rejects.toThrow();
  });
});

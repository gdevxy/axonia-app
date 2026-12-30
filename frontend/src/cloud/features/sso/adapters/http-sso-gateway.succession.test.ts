import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { jsonResponse, urlOf } from "@/test/fetch";

function methodOf(init: RequestInit | undefined): string {
  return init?.method ?? "GET";
}

const succession = {
  predecessorConnectionId: 7,
  predecessorDisplayName: "Acme Okta (old)",
  closesAt: "2026-12-01T12:00:00Z",
  closedAt: null,
  open: true,
  rewrites: { "new.example": "old.example" },
  matchedCount: 412,
  matchesPurged: false,
};

const link = {
  userId: "8f1c2d3e-0000-4000-8000-000000000001",
  displayName: "Jo March",
  matchedAddress: "jo@old.example",
  currentAddress: "jo@new.example",
  matchedBy: "REWRITTEN_ADDRESS",
  linkedAt: "2026-10-01T12:00:00Z",
};

describe("httpSsoGateway successions", () => {
  let fetchSpy: MockInstance<typeof fetch>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("declares a succession and parses the window back", async () => {
    fetchSpy.mockResolvedValue(jsonResponse(succession));

    const declared = await httpSsoGateway.declareSuccession(3, {
      predecessorConnectionId: 7,
      closesAt: "2026-12-01T12:00:00Z",
      rewrites: { "new.example": "old.example" },
    });

    const [input, init] = fetchSpy.mock.calls[0]!;
    expect(urlOf(input)).toContain("/axonia/sso/connections/3/succession");
    expect(methodOf(init)).toBe("PUT");
    expect(JSON.parse(init?.body as string)).toEqual({
      predecessorConnectionId: 7,
      closesAt: "2026-12-01T12:00:00Z",
      rewrites: { "new.example": "old.example" },
    });
    expect(declared).toEqual(succession);
  });

  // A closed window keeps its count and loses everything else, so every field but `open` and
  // `matchedCount` has to survive being null.
  it("parses a closed window, which has no predecessor left", async () => {
    const closed = {
      predecessorConnectionId: null,
      predecessorDisplayName: null,
      closesAt: null,
      closedAt: "2026-10-12T12:00:00Z",
      open: false,
      rewrites: {},
      matchedCount: 412,
      matchesPurged: true,
    };
    fetchSpy.mockResolvedValue(jsonResponse(closed));

    await expect(
      httpSsoGateway.declareSuccession(3, {
        predecessorConnectionId: 7,
        closesAt: "2026-12-01T12:00:00Z",
        rewrites: {},
      }),
    ).resolves.toEqual(closed);
  });

  it("closes a succession", async () => {
    fetchSpy.mockResolvedValue(new Response(null, { status: 204 }));

    await httpSsoGateway.closeSuccession(3);

    const [input, init] = fetchSpy.mock.calls[0]!;
    expect(urlOf(input)).toContain("/axonia/sso/connections/3/succession");
    expect(methodOf(init)).toBe("DELETE");
  });

  it("asks for one page of matches, filtered", async () => {
    fetchSpy.mockResolvedValue(
      jsonResponse({
        content: [],
        page: { size: 20, number: 1, totalElements: 0, totalPages: 0 },
      }),
    );

    await httpSsoGateway.listSuccessionLinks(7, { q: "okafor", page: 1 });

    expect(urlOf(fetchSpy.mock.calls[0]![0])).toContain(
      "/axonia/sso/connections/7/succession/links?q=okafor&page=1&size=20",
    );
  });

  it("carries the member behind the subject", async () => {
    fetchSpy.mockResolvedValue(
      jsonResponse({
        content: [link],
        page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
      }),
    );

    const page = await httpSsoGateway.listSuccessionLinks(7, {
      q: "",
      page: 0,
    });

    expect(page.content[0]?.displayName).toBe(link.displayName);
    expect(page.totalElements).toBe(1);
  });

  // The member is joined to the row, so a subject the join does not resolve comes back null rather
  // than dropping the link. A schema that forgot the nullable would throw on exactly this row and
  // blank the whole page for every match behind it.
  it("still lists a match whose subject does not resolve", async () => {
    const unresolved = {
      userId: "8f1c2d3e-0000-4000-8000-000000000003",
      displayName: null,
      matchedAddress: "gone@old.example",
      currentAddress: null,
      matchedBy: "EXACT_ADDRESS",
      linkedAt: "2026-10-03T12:00:00Z",
    };
    fetchSpy.mockResolvedValue(
      jsonResponse({
        content: [unresolved],
        page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
      }),
    );

    const page = await httpSsoGateway.listSuccessionLinks(7, {
      q: "",
      page: 0,
    });

    expect(page.content[0]?.displayName).toBeNull();
    expect(page.content[0]?.currentAddress).toBeNull();
  });

  it("undoes one match, by subject", async () => {
    fetchSpy.mockResolvedValue(new Response(null, { status: 204 }));

    await httpSsoGateway.undoSuccessionLink(3, "8f1c/2d3e");

    const [input, init] = fetchSpy.mock.calls[0]!;
    // The subject rides in a path segment, so a slash in it must not become one.
    expect(urlOf(input)).toContain(
      "/axonia/sso/connections/3/succession/links/8f1c%2F2d3e",
    );
    expect(methodOf(init)).toBe("DELETE");
  });
});

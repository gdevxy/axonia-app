import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import {
  useCloseSuccession,
  useDeclareSuccession,
  useSuccessionLinks,
  useUndoSuccessionLink,
} from "@/cloud/features/sso/api/use-succession";

vi.mock("@/cloud/features/sso/adapters/http-sso-gateway", () => ({
  httpSsoGateway: {
    declareSuccession: vi.fn(),
    closeSuccession: vi.fn(),
    listSuccessionLinks: vi.fn(),
    undoSuccessionLink: vi.fn(),
  },
}));

const gateway = vi.mocked(httpSsoGateway);

let client: QueryClient;

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
  client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
});

const link = {
  userId: "8f1c2d3e-0000-4000-8000-000000000001",
  displayName: "Jo March",
  matchedAddress: "jo@old.example",
  currentAddress: "jo@new.example",
  matchedBy: "REWRITTEN_ADDRESS" as const,
  linkedAt: "2026-10-01T12:00:00Z",
};

const succession = {
  predecessorConnectionId: 7,
  predecessorDisplayName: "Acme Okta (old)",
  closesAt: "2026-12-01T12:00:00Z",
  closedAt: null,
  open: true,
  rewrites: { "new.example": "old.example" },
  matchedCount: 1,
  matchesPurged: false,
};

const linksPage = {
  content: [link],
  totalElements: 1,
  totalPages: 1,
  number: 0,
  size: 20,
};

describe("useSuccessionLinks", () => {
  it("reads the matches through the gateway", async () => {
    gateway.listSuccessionLinks.mockResolvedValue(linksPage);

    const { result } = renderHook(
      () => useSuccessionLinks(3, { q: "", page: 0 }),
      { wrapper },
    );

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data).toEqual(linksPage);
    expect(gateway.listSuccessionLinks.mock.calls[0]).toEqual([
      3,
      { q: "", page: 0 },
    ]);
  });
});

describe("useDeclareSuccession", () => {
  // The connection carries the succession, so the page reading it has to be refreshed by the
  // write: a declaration that only refreshed the match list would leave the section saying none.
  it("declares it and refreshes the connection it belongs to", async () => {
    gateway.declareSuccession.mockResolvedValue(succession);
    const invalidated = vi.spyOn(client, "invalidateQueries");

    const { result } = renderHook(() => useDeclareSuccession(), { wrapper });
    const body = {
      predecessorConnectionId: 7,
      closesAt: "2026-12-01T12:00:00Z",
      rewrites: {},
    };
    result.current.mutate({ id: 3, body });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.declareSuccession.mock.calls[0]).toEqual([3, body]);
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connection(3),
    });
    // `succession` rides on the connection schema the list parses too, so a list left alone holds
    // the window this write just changed.
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connections(),
    });
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.successionLinks(3),
    });
  });
});

describe("useCloseSuccession", () => {
  it("closes it and refreshes the connection", async () => {
    gateway.closeSuccession.mockResolvedValue(undefined);
    const invalidated = vi.spyOn(client, "invalidateQueries");

    const { result } = renderHook(() => useCloseSuccession(), { wrapper });
    result.current.mutate(3);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.closeSuccession.mock.calls[0]).toEqual([3]);
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connection(3),
    });
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connections(),
    });
  });
});

describe("useUndoSuccessionLink", () => {
  // Undoing one match changes the count the section prints as well as the list, so both reads
  // are refreshed rather than only the one the row lives in.
  it("undoes one match and refreshes both the list and the count", async () => {
    gateway.undoSuccessionLink.mockResolvedValue(undefined);
    const invalidated = vi.spyOn(client, "invalidateQueries");

    const { result } = renderHook(() => useUndoSuccessionLink(), { wrapper });
    result.current.mutate({ connectionId: 3, userId: link.userId });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.undoSuccessionLink.mock.calls[0]).toEqual([3, link.userId]);
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.successionLinks(3),
    });
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connection(3),
    });
  });

  // `ssoKeys.successionLinks(id)` invalidates by prefix: a write must reach every page and
  // filter cached under that connection, not only whichever one happens to be mounted. A test
  // that only checked `invalidateQueries` was called with the bare key would pass even if partial
  // matching never reached a paged entry at all, so this seeds one under a key a naive exact match
  // would miss - a non-default `q` and a non-zero `page` - and checks that entry itself.
  it("invalidates a cached page under a different filter and page", async () => {
    gateway.undoSuccessionLink.mockResolvedValue(undefined);
    const pagedKey = ssoKeys.successionLinks(3, { q: "okafor", page: 1 });
    client.setQueryData(pagedKey, linksPage);

    const { result } = renderHook(() => useUndoSuccessionLink(), { wrapper });
    result.current.mutate({ connectionId: 3, userId: link.userId });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(client.getQueryState(pagedKey)?.isInvalidated).toBe(true);
  });
});

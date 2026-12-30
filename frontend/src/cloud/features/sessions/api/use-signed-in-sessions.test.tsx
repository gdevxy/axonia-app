import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSessionsGateway } from "@/cloud/features/sessions/adapters/http-sessions-gateway";
import { signedInSessionKeys } from "@/cloud/features/sessions/api/query-keys";
import {
  useEndAllSignedInSessions,
  useEndSignedInSession,
} from "@/cloud/features/sessions/api/use-signed-in-sessions";
import type { SignedInSession } from "@/cloud/features/sessions/domain/signed-in-session";
import { ApiError } from "@/lib/api-client";

const here: SignedInSession = {
  id: "sess-here",
  ipAddress: "203.0.113.4",
  startedAt: "2026-08-29T08:00:00Z",
  lastSeenAt: "2026-08-29T10:00:00Z",
  current: true,
};
const elsewhere: SignedInSession = {
  id: "sess-elsewhere",
  ipAddress: "198.51.100.7",
  startedAt: "2026-08-20T08:00:00Z",
  lastSeenAt: "2026-08-28T09:00:00Z",
  current: false,
};

let queryClient: QueryClient;

function wrapper({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
}

beforeEach(() => {
  queryClient = new QueryClient({
    defaultOptions: { mutations: { retry: false }, queries: { retry: false } },
  });
  queryClient.setQueryData(signedInSessionKeys.list(), [here, elsewhere]);
  vi.spyOn(httpSessionsGateway, "endSignedInSession").mockResolvedValue();
  vi.spyOn(httpSessionsGateway, "endAllSignedInSessions").mockResolvedValue();
});

describe("useEndSignedInSession", () => {
  it("drops the ended row without waiting for a refetch", async () => {
    const { result } = renderHook(() => useEndSignedInSession(), { wrapper });

    result.current.mutate(elsewhere.id);

    await waitFor(() => {
      const rows = queryClient.getQueryData<SignedInSession[]>(
        signedInSessionKeys.list(),
      );
      expect(rows?.map((row) => row.id)).toEqual([here.id]);
    });
  });

  // A 404 means a second tab got there first. The member asked for the session to be gone and
  // it is gone, so reporting a failure would only invite a retry that can never do better.
  it("treats an already-gone session as the answer that was asked for", async () => {
    vi.spyOn(httpSessionsGateway, "endSignedInSession").mockRejectedValue(
      new ApiError(404, "no such session"),
    );
    const { result } = renderHook(() => useEndSignedInSession(), { wrapper });

    result.current.mutate(elsewhere.id);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    const rows = queryClient.getQueryData<SignedInSession[]>(
      signedInSessionKeys.list(),
    );
    expect(rows?.map((row) => row.id)).toEqual([here.id]);
  });

  it("leaves the list alone when the call is refused", async () => {
    vi.spyOn(httpSessionsGateway, "endSignedInSession").mockRejectedValue(
      new Error("nope"),
    );
    const { result } = renderHook(() => useEndSignedInSession(), { wrapper });

    result.current.mutate(elsewhere.id);

    await waitFor(() => expect(result.current.isError).toBe(true));
    const rows = queryClient.getQueryData<SignedInSession[]>(
      signedInSessionKeys.list(),
    );
    expect(rows?.map((row) => row.id)).toEqual([here.id, elsewhere.id]);
  });
});

describe("useEndAllSignedInSessions", () => {
  it("asks the backend to end every session at once", async () => {
    const { result } = renderHook(() => useEndAllSignedInSessions(), {
      wrapper,
    });

    result.current.mutate();

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(httpSessionsGateway.endAllSignedInSessions).toHaveBeenCalledTimes(1);
  });
});

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: {
    mergeBatch: vi.fn(),
    split: vi.fn(),
    placeInNamedArea: vi.fn(),
    removeFromNamedArea: vi.fn(),
  },
}));
vi.mock("@/components/ui/notice-queue", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  notify: vi.fn(),
  notifyError: vi.fn(),
}));

import { notify } from "@/components/ui/notice-queue";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";
import { useTagMerge } from "@/features/expertise/api/use-tag-merge";

const gateway = vi.mocked(httpExpertiseGateway);
const notifyMock = vi.mocked(notify);

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  client.setQueryData(expertiseKeys.namedAreas("eng"), [
    { id: 3, name: "Answers", tags: ["yep"] },
    { id: 4, name: "Doubts", tags: ["maybe"] },
  ]);
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe("useTagMerge", () => {
  beforeEach(() => vi.clearAllMocks());

  it("merges the variants into the survivor and raises an undo toast", async () => {
    // given
    gateway.mergeBatch.mockResolvedValue(undefined);
    const { result } = renderHook(() => useTagMerge("eng"), { wrapper });

    // when
    result.current.mergeInto(["yep", "ok"], "yes");

    // then
    await waitFor(() => expect(gateway.mergeBatch.mock.calls).toHaveLength(1));
    expect(gateway.mergeBatch.mock.calls[0]).toEqual([
      "eng",
      ["yep", "ok"],
      "yes",
    ]);
    await waitFor(() => expect(notifyMock).toHaveBeenCalledTimes(1));
    expect(notifyMock.mock.calls[0]?.[0]).toContain("yes");
  });

  it("undo splits every merged variant back out", async () => {
    // given
    gateway.mergeBatch.mockResolvedValue(undefined);
    gateway.split.mockResolvedValue(undefined);
    const { result } = renderHook(() => useTagMerge("eng"), { wrapper });

    // when
    result.current.mergeInto(["yep", "ok"], "yes");
    await waitFor(() => expect(notifyMock).toHaveBeenCalled());
    const action = notifyMock.mock.calls[0]?.[1];
    action?.onPress();

    // then
    await waitFor(() => expect(gateway.split.mock.calls).toHaveLength(2));
    expect(gateway.split.mock.calls).toContainEqual(["eng", "yep"]);
    expect(gateway.split.mock.calls).toContainEqual(["eng", "ok"]);
  });

  it.each([
    ["puts back what the merge took along", "yes", true],
    ["leaves the survivor in the subject it was in", "maybe", false],
  ])("undo %s", async (_what, survivor, isTakenOut) => {
    // given
    gateway.mergeBatch.mockResolvedValue(undefined);
    gateway.split.mockResolvedValue(undefined);
    const { result } = renderHook(() => useTagMerge("eng"), { wrapper });
    result.current.mergeInto(["yep", "ok"], survivor);
    await waitFor(() => expect(notifyMock).toHaveBeenCalled());

    // when
    notifyMock.mock.calls[0]?.[1]?.onPress();

    // then
    await waitFor(() =>
      expect(gateway.placeInNamedArea.mock.calls).toEqual([["eng", 3, "yep"]]),
    );
    expect(gateway.removeFromNamedArea.mock.calls).toEqual(
      isTakenOut ? [["eng", survivor]] : [],
    );
  });

  it("says so when a merge cannot be undone", async () => {
    // given
    gateway.mergeBatch.mockResolvedValue(undefined);
    gateway.split.mockRejectedValue(new Error("nope"));
    const { result } = renderHook(() => useTagMerge("eng"), { wrapper });
    result.current.mergeInto(["ok"], "yes");
    await waitFor(() => expect(notifyMock).toHaveBeenCalled());

    // when
    notifyMock.mock.calls[0]?.[1]?.onPress();

    // then
    const { notifyError } = await import("@/components/ui/notice-queue");
    await waitFor(() =>
      expect(notifyError).toHaveBeenCalledWith(
        "Couldn't undo all of that merge.",
      ),
    );
  });

  it("reports a failure toast when the merge rejects", async () => {
    // given
    gateway.mergeBatch.mockRejectedValue(new Error("nope"));
    const { result } = renderHook(() => useTagMerge("eng"), { wrapper });

    // when
    result.current.mergeInto(["ok"], "yes");

    // then
    const { notifyError } = await import("@/components/ui/notice-queue");
    await waitFor(() => expect(notifyError).toHaveBeenCalled());
  });
});

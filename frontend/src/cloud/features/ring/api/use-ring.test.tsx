import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { setCurrentUserId } from "@/auth/current-user";
import { notifyError } from "@/components/ui/notice-queue";

import { httpRingGateway } from "../adapters/http-ring-gateway";
import type { Ring } from "../domain/ring";
import { ringKeys } from "./query-keys";
import { useWearRing } from "./use-ring";

vi.mock("../adapters/http-ring-gateway", () => ({
  httpRingGateway: { wearRing: vi.fn() },
}));
vi.mock("@/components/ui/notice-queue", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  notifyError: vi.fn(),
}));

const wearRing = vi.mocked(httpRingGateway.wearRing);

let client: QueryClient;

function wrapper({ children }: Readonly<{ children: ReactNode }>) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

function cached() {
  return {
    page: client.getQueryData<Ring | null>(ringKeys.own()),
    avatars: client.getQueryData<Ring | null>(ringKeys.worn("sub-1")),
  };
}

/** One answer per choice, given by the test, so the order of answers is its to decide. */
function heldAnswers() {
  const answers: Array<{ ok: () => void; fail: () => void }> = [];
  wearRing.mockImplementation(
    () =>
      new Promise((resolve, reject) => {
        answers.push({
          ok: () => resolve(),
          fail: () => reject(new Error("rings down")),
        });
      }),
  );
  return answers;
}

beforeEach(() => {
  vi.clearAllMocks();
  setCurrentUserId("sub-1");
  client = new QueryClient();
  client.setQueryData(ringKeys.own(), "GOLD");
  client.setQueryData(ringKeys.worn("sub-1"), "GOLD");
});

afterEach(() => setCurrentUserId(undefined));

describe("useWearRing", () => {
  it.each(["TEAL", null] as const)(
    "shows %s on the page and on every own avatar before the server answers",
    async (ring) => {
      heldAnswers();
      const { result } = renderHook(() => useWearRing(), { wrapper });

      act(() => result.current.mutate(ring));

      await waitFor(() =>
        expect(cached()).toEqual({ page: ring, avatars: ring }),
      );
      expect(wearRing).toHaveBeenCalledWith(ring);
    },
  );

  it("puts the former ring back and says so when the server refuses", async () => {
    const answers = heldAnswers();
    const { result } = renderHook(() => useWearRing(), { wrapper });
    act(() => result.current.mutate("TEAL"));
    await waitFor(() => expect(answers).toHaveLength(1));
    expect(cached().page).toBe("TEAL");

    act(() => answers[0]!.fail());

    await waitFor(() =>
      expect(cached()).toEqual({ page: "GOLD", avatars: "GOLD" }),
    );
    expect(notifyError).toHaveBeenCalledWith(
      "Could not save the ring. Try again.",
    );
  });

  it("sends quick choices one after another, so the last one clicked is kept", async () => {
    const answers = heldAnswers();
    const { result } = renderHook(() => useWearRing(), { wrapper });
    act(() => {
      result.current.mutate("TEAL");
      result.current.mutate("EMBER");
    });
    await waitFor(() => expect(cached().page).toBe("EMBER"));
    expect(wearRing.mock.calls.map(([ring]) => ring)).toEqual(["TEAL"]);

    act(() => answers[0]!.ok());

    await waitFor(() =>
      expect(wearRing.mock.calls.map(([ring]) => ring)).toEqual([
        "TEAL",
        "EMBER",
      ]),
    );
  });

  it("keeps a later choice on show when an earlier one fails", async () => {
    const answers = heldAnswers();
    const { result } = renderHook(() => useWearRing(), { wrapper });
    act(() => {
      result.current.mutate("TEAL");
      result.current.mutate("EMBER");
    });
    await waitFor(() => expect(answers).toHaveLength(1));

    act(() => answers[0]!.fail());

    await waitFor(() => expect(answers).toHaveLength(2));
    expect(cached()).toEqual({ page: "EMBER", avatars: "EMBER" });
  });

  it("asks the server again once the last choice has settled", async () => {
    const answers = heldAnswers();
    const { result } = renderHook(() => useWearRing(), { wrapper });
    act(() => result.current.mutate("TEAL"));
    await waitFor(() => expect(answers).toHaveLength(1));

    act(() => answers[0]!.ok());

    await waitFor(() =>
      expect(client.getQueryState(ringKeys.own())?.isInvalidated).toBe(true),
    );
    expect(client.getQueryState(ringKeys.worn("sub-1"))?.isInvalidated).toBe(
      true,
    );
  });
});

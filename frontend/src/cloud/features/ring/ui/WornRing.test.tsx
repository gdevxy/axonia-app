import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpRingGateway } from "../adapters/http-ring-gateway";
import { ringKeys } from "../api/query-keys";
import { WornRing } from "./WornRing";

vi.mock("../adapters/http-ring-gateway", () => ({
  httpRingGateway: { resolveRings: vi.fn() },
}));

const resolveRings = vi.mocked(httpRingGateway.resolveRings);

let client: QueryClient;

function renderRings(subjects: string[]) {
  function Face({ subject }: Readonly<{ subject: string }>): ReactNode {
    return (
      <span data-testid={`face-${subject}`} className="relative inline-flex">
        <WornRing subject={subject} />
      </span>
    );
  }
  return render(
    <QueryClientProvider client={client}>
      {subjects.map((subject) => (
        <Face key={subject} subject={subject} />
      ))}
    </QueryClientProvider>,
  );
}

function ringOf(subject: string): string | null {
  return (
    screen
      .getByTestId(`face-${subject}`)
      .querySelector("[data-ring]")
      ?.getAttribute("data-ring") ?? null
  );
}

beforeEach(() => {
  client = new QueryClient();
  resolveRings.mockResolvedValue([]);
});

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
});

const FIVE_MINUTES = 5 * 60 * 1000;

async function drawnAndSettled(subject: string) {
  renderRings([subject]).unmount();
  await waitFor(() =>
    expect(client.getQueryState(ringKeys.worn(subject))?.status).toBe(
      "success",
    ),
  );
}

describe("WornRing", () => {
  it("draws the ring the server serves for the subject", async () => {
    resolveRings.mockResolvedValue([{ subject: "bob", ring: "EMBER" }]);

    renderRings(["bob"]);

    await waitFor(() => expect(ringOf("bob")).toBe("EMBER"));
  });

  it("draws nothing for somebody the server serves no ring", async () => {
    renderRings(["bob"]);

    await waitFor(() => expect(resolveRings).toHaveBeenCalled());
    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });

  it("asks once for every person a page draws", async () => {
    renderRings(["carol", "bob"]);

    await waitFor(() => expect(resolveRings).toHaveBeenCalledOnce());
    expect(resolveRings).toHaveBeenCalledWith(["bob", "carol"]);
  });

  it("draws nothing, and breaks nothing, when the lookup fails", async () => {
    resolveRings.mockRejectedValue(new Error("rings down"));

    renderRings(["bob"]);

    await waitFor(() => expect(resolveRings).toHaveBeenCalled());
    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });

  it("redraws a ring as soon as a new one is known", async () => {
    resolveRings.mockResolvedValue([
      { subject: "sub-1", ring: "GOLD" },
      { subject: "bob", ring: "TEAL" },
    ]);
    renderRings(["sub-1", "bob"]);
    await waitFor(() => expect(ringOf("sub-1")).toBe("GOLD"));

    act(() => {
      client.setQueryData(ringKeys.worn("sub-1"), "FERN");
    });

    await waitFor(() => expect(ringOf("sub-1")).toBe("FERN"));
    expect(ringOf("bob")).toBe("TEAL");
  });

  // The test client holds nothing (`staleTime: 0`), so a held subject is the hook's own doing: a
  // page drawn again just inside five minutes asks only for the person it has not seen.
  it("holds a ring five minutes, and asks again once they have passed", async () => {
    vi.useFakeTimers({ toFake: ["Date"] });
    await drawnAndSettled("bob");
    const drawnAt = client.getQueryState(ringKeys.worn("bob"))!.dataUpdatedAt;

    vi.setSystemTime(drawnAt + FIVE_MINUTES - 1);
    renderRings(["bob", "carol"]).unmount();
    await waitFor(() => expect(resolveRings).toHaveBeenCalledTimes(2));
    expect(resolveRings).toHaveBeenLastCalledWith(["carol"]);

    vi.setSystemTime(drawnAt + FIVE_MINUTES + 1);
    renderRings(["bob"]);
    await waitFor(() => expect(resolveRings).toHaveBeenCalledTimes(3));
    expect(resolveRings).toHaveBeenLastCalledWith(["bob"]);
  });

  it("holds a failed lookup as no ring, without asking again", async () => {
    resolveRings.mockRejectedValue(new Error("rings down"));
    await drawnAndSettled("bob");

    renderRings(["bob", "carol"]);
    await waitFor(() => expect(resolveRings).toHaveBeenCalledTimes(2));

    expect(resolveRings).toHaveBeenLastCalledWith(["carol"]);
    expect(client.getQueryData(ringKeys.worn("bob"))).toBeNull();
    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });
});

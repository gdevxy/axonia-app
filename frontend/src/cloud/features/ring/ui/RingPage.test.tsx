import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpRingGateway } from "../adapters/http-ring-gateway";
import { RingPage } from "./RingPage";

vi.mock("../adapters/http-ring-gateway", () => ({
  httpRingGateway: { ownRing: vi.fn(), wearRing: vi.fn() },
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: { id: "sub-1", displayName: "Alice Anderson" } }),
}));

const ownRing = vi.mocked(httpRingGateway.ownRing);
const wearRing = vi.mocked(httpRingGateway.wearRing);

function renderPage() {
  render(
    <QueryClientProvider
      client={
        new QueryClient({ defaultOptions: { queries: { retry: false } } })
      }
    >
      <RingPage />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  wearRing.mockReturnValue(new Promise(() => {}));
});

describe("RingPage", () => {
  it("shows somebody who never chose a ring their bare avatar, with None chosen", async () => {
    ownRing.mockResolvedValue(null);

    renderPage();

    expect(await screen.findByRole("radio", { name: "None" })).toBeChecked();
    expect(screen.getByText("AA")).toBeInTheDocument();
    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
  });

  it("puts the chosen ring around the avatar on the click", async () => {
    ownRing.mockResolvedValue(null);
    renderPage();

    await userEvent.click(await screen.findByRole("radio", { name: "Teal" }));

    await waitFor(() =>
      expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
        "data-ring",
        "TEAL",
      ),
    );
    expect(screen.getByRole("radio", { name: "Teal" })).toBeChecked();
    expect(wearRing).toHaveBeenCalledWith("TEAL");
  });

  it("takes the ring off on the click", async () => {
    ownRing.mockResolvedValue("GOLD");
    renderPage();

    await userEvent.click(await screen.findByRole("radio", { name: "None" }));

    await waitFor(() =>
      expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument(),
    );
    expect(wearRing).toHaveBeenCalledWith(null);
  });

  it("offers another try, and no picker, when the ring could not be read", async () => {
    ownRing.mockRejectedValue(new Error("rings down"));

    renderPage();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load the ring.",
    );
    expect(screen.queryByRole("radiogroup")).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Avatar ring" }),
    ).toBeInTheDocument();
  });
});

import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

const mockUseSessions = vi.fn();

vi.mock("@/cloud/features/sessions/api/use-signed-in-sessions", () => ({
  useSignedInSessions: () => mockUseSessions() as never,
  useEndSignedInSession: () => ({ mutate: vi.fn(), isPending: false }),
  useEndAllSignedInSessions: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/auth/core/session-client", () => ({ endSession: vi.fn() }));

import { SignedInSessionsPage } from "./SignedInSessionsPage";

// Split from SignedInSessionsPage.test.tsx at the 300-line ceiling: what the page says when the
// list could not be read.

const refetch = vi.fn(() => Promise.resolve());

beforeEach(() => {
  vi.clearAllMocks();
});

describe("the list that could not be read", () => {
  it("says so, and asks again when told to", async () => {
    mockUseSessions.mockReturnValue({
      data: undefined,
      isLoading: false,
      errorUpdateCount: 1,
      isFetching: false,
      refetch,
    });
    render(<SignedInSessionsPage />);

    await userEvent.click(screen.getByRole("button", { name: "Try again" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the sessions.",
    );
    expect(refetch).toHaveBeenCalledOnce();
  });

  it("stays on the failure while it is asked for again, never loading", () => {
    mockUseSessions.mockReturnValue({
      data: undefined,
      isLoading: true,
      errorUpdateCount: 1,
      isFetching: true,
      refetch,
    });
    render(<SignedInSessionsPage />);

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the sessions.",
    );
    expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
  });
});

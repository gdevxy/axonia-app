import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

const HERE = {
  id: "sess-here",
  ipAddress: "203.0.113.4",
  startedAt: "2026-08-29T08:00:00Z",
  lastSeenAt: "2026-08-29T10:00:00Z",
  current: true,
};
const ELSEWHERE = {
  id: "sess-elsewhere",
  ipAddress: "198.51.100.7",
  startedAt: "2026-08-20T08:00:00Z",
  lastSeenAt: "2026-08-28T09:00:00Z",
  current: false,
};

const mockUseSessions = vi.fn();
const mockEndOne = vi.fn();
const mockEndAll = vi.fn();
const endOneMutate = vi.fn();
const endAllMutate = vi.fn();
const mockEndSession = vi.fn();

vi.mock("@/cloud/features/sessions/api/use-signed-in-sessions", () => ({
  useSignedInSessions: () => mockUseSessions() as never,
  useEndSignedInSession: () => mockEndOne() as never,
  useEndAllSignedInSessions: () => mockEndAll() as never,
}));

vi.mock("@/auth/core/session-client", () => ({
  endSession: () => mockEndSession() as never,
}));

import { SignedInSessionsPage } from "./SignedInSessionsPage";

/** Only the half of react-query's mutate options this page passes, so the stubs stay typed. */
interface MutateCallbacks {
  onSuccess?: () => void;
}

function runOnSuccess(_variables: unknown, options?: MutateCallbacks): void {
  options?.onSuccess?.();
}

function mutationStub(mutate: ReturnType<typeof vi.fn>) {
  return {
    mutate,
    reset: vi.fn(),
    isPending: false,
    isError: false,
    error: null,
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  mockUseSessions.mockReturnValue({
    data: [HERE, ELSEWHERE],
    isLoading: false,
    isError: false,
  });
  mockEndOne.mockReturnValue(mutationStub(endOneMutate));
  mockEndAll.mockReturnValue(mutationStub(endAllMutate));
  endOneMutate.mockImplementation(runOnSuccess);
  endAllMutate.mockImplementation(runOnSuccess);
  // The page chains off what this returns, so it has to be a promise. Built per call rather
  // than handed a stored one, so a rejection is only ever created by the test that wants it.
  mockEndSession.mockImplementation(() => Promise.resolve());
});

// Split from SignedInSessionsPage.test.tsx at the 300-line ceiling, along the seam the page
// itself has: everything here is about this browser leaving, which is the half that reaches
// past the mutation into the edge's own sign-out. The other file covers the list and ending a
// session that is not this one.

describe("ending the session in use", () => {
  it("warns that this browser goes with it, and clears the edge cookie too", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(screen.getByRole("button", { name: "End this session" }));
    expect(
      screen.getByRole("heading", { name: "End the current session?" }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Sign out" }));

    expect(endOneMutate).toHaveBeenCalledWith("sess-here", expect.anything());
    expect(mockEndSession).toHaveBeenCalledTimes(1);
  });

  // The sign-out is a round trip. Closing the dialog the moment the mutation returned would
  // leave a page that looks signed in and still works for the whole of it, with nothing said.
  it("holds the confirmation up, disabled, until the browser actually leaves", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(screen.getByRole("button", { name: "End this session" }));
    await user.click(screen.getByRole("button", { name: "Sign out" }));

    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Sign out" })).toBeDisabled();
  });

  // Asserted through the effect the catch produces rather than through the rejection itself: a
  // mock records its own handler on a rejected promise, so a test watching for an unhandled one
  // passes whether or not the catch is there. Re-enabling the buttons is only reachable from
  // inside it, so deleting the catch fails this.
  it("lets the member out again if the sign-out itself never lands", async () => {
    mockEndSession.mockImplementation(() =>
      Promise.reject(new Error("offline")),
    );
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(screen.getByRole("button", { name: "End this session" }));
    await user.click(screen.getByRole("button", { name: "Sign out" }));

    await waitFor(() =>
      expect(screen.getByRole("button", { name: "Cancel" })).toBeEnabled(),
    );
    expect(screen.getByRole("button", { name: "Sign out" })).toBeEnabled();
  });
});

describe("naming the session in the confirmation", () => {
  it("names the session by both its device and its address in the confirmation", async () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      await screen.findByRole("button", {
        name: "End the Chrome on macOS session from 198.51.100.7",
      }),
    );

    expect(
      await screen.findByText(
        /The Chrome on macOS session from 198\.51\.100\.7 ends/,
      ),
    ).toBeInTheDocument();
  });

  it("names the session by its device alone in the confirmation when no address was recorded", async () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, ipAddress: null, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      await screen.findByRole("button", {
        name: "End the Chrome on macOS session",
      }),
    );

    expect(
      await screen.findByText(/The Chrome on macOS session ends/),
    ).toBeInTheDocument();
  });

  it("falls back to the address when no device was recorded", async () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: null }],
      isLoading: false,
      isError: false,
    });
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      await screen.findByRole("button", {
        name: "End the session from 198.51.100.7",
      }),
    );

    expect(
      await screen.findByText(/The session from 198.51.100.7 ends/),
    ).toBeInTheDocument();
  });
});

describe("signing out everywhere", () => {
  it("is a confirmation rather than a bare button", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "Sign out everywhere" }),
    );

    expect(
      screen.getByRole("heading", { name: "Sign out everywhere?" }),
    ).toBeInTheDocument();
    expect(endAllMutate).not.toHaveBeenCalled();
  });

  it("signs this browser out of the edge as well on confirm", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "Sign out everywhere" }),
    );
    await user.click(screen.getByRole("button", { name: "Sign out" }));

    expect(endAllMutate).toHaveBeenCalledTimes(1);
    expect(mockEndSession).toHaveBeenCalledTimes(1);
  });

  it("stays disabled through the navigation, so a second click cannot spend the budget", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "Sign out everywhere" }),
    );
    const confirm = screen.getByRole("button", { name: "Sign out" });
    await user.click(confirm);
    await user.click(confirm);

    expect(confirm).toBeDisabled();
    expect(endAllMutate).toHaveBeenCalledTimes(1);
  });
});

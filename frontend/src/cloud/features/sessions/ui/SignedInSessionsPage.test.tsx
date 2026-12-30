import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api-client";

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

describe("the list", () => {
  it("renders one row per session and marks the one in use", () => {
    render(<SignedInSessionsPage />);

    expect(screen.getAllByRole("listitem")).toHaveLength(2);
    expect(screen.getByText("203.0.113.4")).toBeInTheDocument();
    expect(screen.getByText("198.51.100.7")).toBeInTheDocument();
    expect(screen.getByText("This session")).toBeInTheDocument();
  });

  it("reads recency relatively, with the exact moment on the title", () => {
    render(<SignedInSessionsPage />);

    const [lastSeen] = screen.getAllByText(/^Last seen/, {
      selector: "span[title]",
    });
    expect(lastSeen?.textContent).toMatch(/ago$/);
    expect(lastSeen).toHaveAttribute("title", expect.stringContaining("2026"));
  });

  it("names a row by the device it was reached from", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(screen.getByText("Chrome on macOS")).toBeInTheDocument();
    expect(screen.getByText("198.51.100.7")).toBeInTheDocument();
  });

  it("says so plainly for a session it never observed a device for", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: null }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(screen.getByText("Device not recorded")).toBeInTheDocument();
  });

  it("names the row in the button that ends it, by both device and address", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(
      screen.getByRole("button", {
        name: "End the Chrome on macOS session from 198.51.100.7",
      }),
    ).toBeInTheDocument();
  });

  it("falls back to the device alone in the button when no address was recorded", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, ipAddress: null, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(
      screen.getByRole("button", { name: "End the Chrome on macOS session" }),
    ).toBeInTheDocument();
  });

  // IconButton sets this label as the button's entire accessible name. Two sessions reached
  // from the same device used to collapse to the same name, leaving a screen-reader user
  // navigating by button with nothing left to tell them apart. The address, carried whenever
  // both facts are known, is what keeps them distinct.
  it("keeps two same-device sessions distinguishable by their end button", () => {
    mockUseSessions.mockReturnValue({
      data: [
        { ...HERE, current: false, deviceLabel: "Chrome on macOS" },
        { ...ELSEWHERE, deviceLabel: "Chrome on macOS" },
      ],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(
      screen.getByRole("button", {
        name: "End the Chrome on macOS session from 203.0.113.4",
      }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", {
        name: "End the Chrome on macOS session from 198.51.100.7",
      }),
    ).toBeInTheDocument();
  });

  // What the device headline killed was the ban on naming a device at all: "chrome" or
  // "windows" now shows up on purpose, because it is what a member recognises the row by. What
  // it did not kill is the ban on naming a PLACE, which the identity provider never sends and
  // this list must never invent - so the guard moves to the words a location would need.
  it("names no place, only what the browser said about itself", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, deviceLabel: "Chrome on macOS" }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(document.body.textContent).not.toMatch(/location|city|country/i);
  });

  // The line is longest on the narrowest screen, where it used to wrap after "Last seen 2
  // minutes" and strand "ago" on its own. Each fact holds together instead.
  it("keeps each timestamp fact on one line of its own", () => {
    render(<SignedInSessionsPage />);

    for (const fact of screen.getAllByText(/^(Last seen|Started)/, {
      selector: "span[title]",
    })) {
      expect(fact.className).toContain("whitespace-nowrap");
    }
  });

  it("does not read a missing address out as though it were one", () => {
    mockUseSessions.mockReturnValue({
      data: [{ ...ELSEWHERE, ipAddress: null }],
      isLoading: false,
      isError: false,
    });
    render(<SignedInSessionsPage />);

    expect(
      screen.getByRole("button", {
        name: "End the session with no recorded device or address",
      }),
    ).toBeInTheDocument();
  });
});

describe("ending another session", () => {
  it("asks first, naming the address it is about to end", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "End the session from 198.51.100.7" }),
    );

    expect(
      screen.getByRole("heading", { name: "End this session?" }),
    ).toBeInTheDocument();
    const dialog = within(screen.getByRole("alertdialog"));
    expect(dialog.getByText(/198\.51\.100\.7/)).toBeInTheDocument();
    expect(endOneMutate).not.toHaveBeenCalled();
  });

  it("ends it on confirm and leaves this browser signed in", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "End the session from 198.51.100.7" }),
    );
    await user.click(screen.getByRole("button", { name: "End" }));

    expect(endOneMutate).toHaveBeenCalledWith(
      "sess-elsewhere",
      expect.anything(),
    );
    expect(mockEndSession).not.toHaveBeenCalled();
  });

  it("ends nothing when the confirmation is dismissed", async () => {
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "End the session from 198.51.100.7" }),
    );
    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(endOneMutate).not.toHaveBeenCalled();
    expect(
      screen.queryByRole("heading", { name: "End this session?" }),
    ).not.toBeInTheDocument();
  });

  it("names the budget when the backend refuses on rate", async () => {
    mockEndOne.mockReturnValue({
      ...mutationStub(endOneMutate),
      isError: true,
      error: new ApiError(429, "too many"),
    });
    const user = userEvent.setup({ delay: null });
    render(<SignedInSessionsPage />);

    await user.click(
      screen.getByRole("button", { name: "End the session from 198.51.100.7" }),
    );

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Too many attempts in a short time.",
    );
  });
});

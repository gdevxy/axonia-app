import { act, renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useTestLink } from "@/cloud/features/sso/api/use-test-link";
import type { TestTicket } from "@/cloud/features/sso/domain/sso-connection";

const mintMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

interface MintHandlers {
  onSuccess: (ticket: TestTicket) => void;
  onError: (error: unknown) => void;
}

const MINTED: TestTicket = {
  ticket: "axt_route",
  expiresAt: "2026-09-09T10:30:00Z",
};

function answersWith(handle: (handlers: MintHandlers) => void) {
  mintMutate.mockImplementation(
    (_input: { id: number; alias: string }, handlers: MintHandlers) => {
      handle(handlers);
    },
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: mintMutate,
    isPending: false,
  } as never);
});

describe("useTestLink", () => {
  it("holds no ticket and no refusal until one is asked for", () => {
    const { result } = renderHook(() => useTestLink(4, "acme-saml--acme-corp"));

    expect(result.current.ticket).toBeNull();
    expect(result.current.error).toBeNull();
    expect(mintMutate).not.toHaveBeenCalled();
  });

  // The whole reason a ticket names a route: a link minted for another alias walks the sign-in
  // through another domain's provider and proves nothing about this one.
  it("mints for the connection and the alias it was given", () => {
    const { result } = renderHook(() => useTestLink(4, "acme-saml--acme-corp"));

    act(() => result.current.createLink());

    expect(mintMutate).toHaveBeenCalledWith(
      { id: 4, alias: "acme-saml--acme-corp" },
      expect.anything(),
    );
  });

  it("keeps the ticket the mint came back with", () => {
    answersWith((handlers) => handlers.onSuccess(MINTED));
    const { result } = renderHook(() => useTestLink(4, "acme-saml"));

    act(() => result.current.createLink());

    expect(result.current.ticket).toEqual(MINTED);
    expect(result.current.error).toBeNull();
  });

  it("reports the refusal in the words the backend gave", () => {
    answersWith((handlers) =>
      handlers.onError(new Error("Too many requests. Try again later.")),
    );
    const { result } = renderHook(() => useTestLink(4, "acme-saml"));

    act(() => result.current.createLink());

    expect(result.current.error).toBe("Too many requests. Try again later.");
    expect(result.current.ticket).toBeNull();
  });

  // Something that is not an Error carries no sentence to show, and a blank line under the button
  // would read as the mint having worked.
  it("falls back to its own sentence when the refusal carries none", () => {
    answersWith((handlers) => handlers.onError("nothing useful"));
    const { result } = renderHook(() => useTestLink(4, "acme-saml"));

    act(() => result.current.createLink());

    expect(result.current.error).toBe("The test link could not be created.");
  });

  // A refusal left on screen beside a fresh ticket says the mint failed when it did not.
  it("clears an earlier refusal the moment the next mint is asked for", () => {
    answersWith((handlers) =>
      handlers.onError(new Error("Too many requests.")),
    );
    const { result } = renderHook(() => useTestLink(4, "acme-saml"));
    act(() => result.current.createLink());

    answersWith((handlers) => handlers.onSuccess(MINTED));
    act(() => result.current.createLink());

    expect(result.current.error).toBeNull();
    expect(result.current.ticket).toEqual(MINTED);
  });

  it("passes the mint's pending state through, so the ask can be disabled", () => {
    vi.mocked(useMintTestTicket).mockReturnValue({
      mutate: mintMutate,
      isPending: true,
    } as never);

    const { result } = renderHook(() => useTestLink(4, "acme-saml"));

    expect(result.current.isPending).toBe(true);
  });
});

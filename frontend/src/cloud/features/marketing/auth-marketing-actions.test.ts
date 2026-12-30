import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useAuth } from "@/auth/session";

import { useAuthMarketingActions } from "./auth-marketing-actions";

vi.mock("@/auth/session", () => ({ useAuth: vi.fn() }));
const mockUseAuth = vi.mocked(useAuth);

describe("useAuthMarketingActions", () => {
  const signinRedirect = vi.fn();

  beforeEach(() => {
    signinRedirect.mockReset();
    mockUseAuth.mockReturnValue({ signinRedirect } as never);
  });

  it("starts a sign-in that returns to starting a guild in Discover", () => {
    // given
    const { result } = renderHook(() => useAuthMarketingActions());
    // when
    result.current.startFree();
    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      state: { returnTo: "/discover?start=guild" },
    });
  });

  it("starts a plain sign-in when Sign in is pressed", () => {
    // given
    const { result } = renderHook(() => useAuthMarketingActions());
    // when
    result.current.signIn();
    // then
    expect(signinRedirect).toHaveBeenCalledWith();
  });
});

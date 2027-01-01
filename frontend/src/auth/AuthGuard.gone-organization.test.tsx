import { act, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  lastOrganizationId,
  noticeOrganizationToken,
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { AuthGuard } from "@/auth/AuthGuard";
import { AuthProvider } from "@/auth/session";
import { SESSION_REFUSED } from "@/auth/SessionRefused";
import { setAccessToken } from "@/auth/token";
import { apiFetch } from "@/lib/api-client";
import { jsonResponse } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

const renewOnce = vi.fn();
const startLogin = vi.fn();

vi.mock("@/auth/core/session-client", () => ({
  renewOnce: () => renewOnce() as unknown,
  startLogin: (options?: unknown) => startLogin(options) as unknown,
  endSession: vi.fn(),
}));

const SIGN_IN_STARTED = "axonia.sign-in-started";
const WITHOUT_ORGANIZATION = { scope: "openid profile email" };

/** The page back from a sign-in this tab started moments ago, holding a token for `org`. */
async function backFromSignIn(org?: string) {
  const claims = btoa(JSON.stringify({ sub: "bob", ...(org && { org }) }));
  renewOnce.mockResolvedValue({
    user: { access_token: `h.${claims}.s`, profile: { sub: "bob" } },
    expiresIn: 300,
  });
  sessionStorage.setItem(SIGN_IN_STARTED, String(Date.now()));
  const view = render(
    <ThemeProvider>
      <AuthProvider>
        <AuthGuard>
          <p>the page</p>
        </AuthGuard>
      </AuthProvider>
    </ThemeProvider>,
    inQueryClient(),
  );
  await screen.findByText("the page");
  return view;
}

async function refusedWith(code?: string) {
  vi.spyOn(globalThis, "fetch").mockResolvedValue(jsonResponse({ code }, 401));
  await act(() => apiFetch("/axonia/me").catch(() => undefined));
}

beforeEach(() => {
  localStorage.setItem("axonia.account", "bob");
});

afterEach(() => {
  setAccessToken(undefined);
  noticeOrganizationToken(undefined);
  vi.restoreAllMocks();
  vi.clearAllMocks();
  localStorage.clear();
  sessionStorage.clear();
});

describe("a session standing in an organization that is gone, moments after a sign-in", () => {
  it("signs in again without it and forgets it", async () => {
    // given
    setStoredActiveOrganizationId("northwind");
    await backFromSignIn("northwind");

    // when
    await refusedWith("unknown_organization");

    // then
    await waitFor(() =>
      expect(startLogin).toHaveBeenCalledExactlyOnceWith(WITHOUT_ORGANIZATION),
    );
    expect(storedActiveOrganizationId()).toBeUndefined();
    expect(lastOrganizationId()).toBeUndefined();
    expect(screen.queryByText(SESSION_REFUSED)).not.toBeInTheDocument();
  });

  it("keeps the organization another tab has entered since", async () => {
    // given
    await backFromSignIn("northwind");
    setStoredActiveOrganizationId("fabrikam");

    // when
    await refusedWith("unknown_organization");

    // then
    await waitFor(() =>
      expect(startLogin).toHaveBeenCalledExactlyOnceWith({
        scope: "openid profile email organization:fabrikam",
      }),
    );
  });

  it("says so rather than go round when the same one comes back", async () => {
    // given
    const { unmount } = await backFromSignIn("northwind");
    await refusedWith("unknown_organization");
    unmount();
    startLogin.mockClear();
    setStoredActiveOrganizationId("northwind");
    await backFromSignIn("northwind");

    // when
    await refusedWith("unknown_organization");

    // then
    expect(await screen.findByText(SESSION_REFUSED)).toBeVisible();
    expect(startLogin).not.toHaveBeenCalled();
    expect(storedActiveOrganizationId()).toBeUndefined();
  });
});

describe("any other refusal moments after a sign-in", () => {
  it.each([
    ["a server that refuses the session itself", "northwind", undefined],
    [
      "an installation without its organization, which no token names",
      undefined,
      "unknown_organization",
    ],
  ])("is still told for %s", async (_, org, code) => {
    // given
    await backFromSignIn(org);

    // when
    await refusedWith(code);

    // then
    expect(await screen.findByText(SESSION_REFUSED)).toBeVisible();
    expect(startLogin).not.toHaveBeenCalled();
  });
});

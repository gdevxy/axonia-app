import { act, render, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import App from "@/App";
import { noticeStore } from "@/components/ui/notice-queue";
import { selfHostedEdition } from "@/selfhosted/edition";
import { stubFetchRoutes } from "@/test/fetch-routes";

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isAuthenticated: true,
    signinRedirect: vi.fn(),
    user: {
      access_token: `h.${btoa('{"sub":"bob","org":"default"}')}.s`,
      profile: { sub: "bob" },
    },
  }),
}));

function visit(path: string) {
  stubFetchRoutes({});
  window.history.pushState({}, "", path);
  render(
    <App
      edition={{
        ...selfHostedEdition,
        publicRoutes: [{ path: "/open", element: <p>open page</p> }],
        authenticatedRoutes: [{ path: "/bare", element: <p>bare page</p> }],
      }}
    />,
  );
}

function loseSignIn() {
  act(() => {
    noticeStore.raise({
      title: "Sign-in is unavailable.",
      tone: "neutral",
      action: { label: "Sign in", onPress: vi.fn() },
      lasting: true,
    });
  });
}

afterEach(() => {
  act(() => noticeStore.clear());
  vi.restoreAllMocks();
  window.history.pushState({}, "", "/");
});

describe("App, when something has to be said", () => {
  it.each([
    "/open",
    "/bare",
    "/docs/agent-overview",
    "/settings/account/privacy",
  ])("says it once on %s, in the shell or outside it", async (path) => {
    // given
    visit(path);

    // when
    loseSignIn();

    // then
    const notice = await screen.findByTestId("notice");
    expect(
      within(notice).getByRole("button", { name: "Sign in" }),
    ).toBeInTheDocument();
  });
});

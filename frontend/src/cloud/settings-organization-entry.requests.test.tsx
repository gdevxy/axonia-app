import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it,
  type MockInstance,
  vi,
} from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { renderInEdition } from "@/cloud/edition.test-helpers";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signInOrgless, signOutOfTest } from "@/test/access-token";
import { jsonResponse, urlOf } from "@/test/fetch";
import { forceMobileViewport, restoreViewport } from "@/test/viewport";
import { ThemeProvider } from "@/theme/ThemeProvider";

// Permissions, the current organization and the privacy page are all real here: the point is
// which requests an org-less mount sends, and a mocked permission hook would hide exactly that.
vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signoutRedirect: vi.fn(),
  }),
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: { id: "sub-1", displayName: "Alice Anderson", email: null },
  }),
}));
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

let fetchSpy: MockInstance<typeof fetch>;

beforeEach(() => {
  forceMobileViewport();
  signInOrgless();
  // A person in no organization: the memberships answer empty, and anything else refuses.
  fetchSpy = vi
    .spyOn(globalThis, "fetch")
    .mockImplementation((input) =>
      Promise.resolve(
        new URL(urlOf(input)).pathname === "/axonia/me/organizations"
          ? jsonResponse([])
          : jsonResponse({}, 401),
      ),
    );
});

afterEach(() => {
  fetchSpy.mockRestore();
  restoreViewport();
  signOutOfTest();
});

function renderAt(path: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return renderInEdition(
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>{SettingsRoutes({ base: "", edition: cloudEdition })}</Routes>
        </MemoryRouter>
      </ThemeProvider>
    </QueryClientProvider>,
  );
}

function requestedUrls(): string[] {
  return fetchSpy.mock.calls.map(([input]) => urlOf(input));
}

describe("account settings for a person with no organization, permissions unmocked", () => {
  it("sends the organization surface to account settings, asking only which organizations to enter", async () => {
    // when
    renderAt("/settings/organization");

    // then
    expect(
      await screen.findByRole("heading", { name: "Account" }),
    ).toBeInTheDocument();
    expect(requestedUrls().map((url) => new URL(url).pathname)).toEqual([
      "/axonia/me/organizations",
    ]);
  });
});

import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { useSearchParams } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { MyOrganization } from "@/features/admin/domain/my-organization";

vi.mock("@/cloud/features/hubs/ui/DiscoverPage", () => ({
  DiscoverPage: function Lobby() {
    const [, setSearchParams] = useSearchParams();
    return (
      <div>
        <p>discover-lobby</p>
        <button type="button" onClick={() => setSearchParams({})}>
          give up
        </button>
      </div>
    );
  },
}));

const signinRedirect = vi.fn();
const ORGLESS_TOKEN = `h.${btoa(JSON.stringify({ sub: "u1" }))}.s`;

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: { access_token: ORGLESS_TOKEN, profile: { sub: "u1" } },
    signinRedirect,
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
  }),
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: undefined, isError: false }),
}));

const memberships = vi.fn<() => readonly MyOrganization[]>();
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({ data: memberships(), isError: false }),
}));

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
  sessionStorage.clear();
  window.history.pushState({}, "", "/discover?start=guild");
});

describe("signing in to start a guild", () => {
  it.each([
    ["one community", [{ id: "rust", name: "Rust", kind: "HUB" }]],
    ["a company", [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }]],
    [
      "a company and a community",
      [
        { id: "acme", name: "Acme", kind: "ENTERPRISE" },
        { id: "rust", name: "Rust", kind: "HUB" },
      ],
    ],
  ] satisfies [string, MyOrganization[]][])(
    "lets a member of %s start a guild before anything else",
    (_, data) => {
      // given
      memberships.mockReturnValue(data);

      // when
      renderApp();

      // then
      expect(screen.getByText("discover-lobby")).toBeInTheDocument();
      expect(signinRedirect).not.toHaveBeenCalled();
    },
  );

  it("lands a member in their organization once starting a guild is given up", async () => {
    // given
    memberships.mockReturnValue([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
    ]);
    renderApp();

    // when
    await userEvent.click(screen.getByRole("button", { name: "give up" }));

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/" },
    });
  });
});

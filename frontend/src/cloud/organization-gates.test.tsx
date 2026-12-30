import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import {
  signInOrgless,
  signInScopedTo,
  signOutOfTest,
} from "@/test/access-token";

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
const signinRedirect = vi.fn();
vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
const mockUseMyOrganizations = vi.fn();
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: (options: unknown) =>
    mockUseMyOrganizations(options) as unknown,
}));

const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);

function Landed() {
  const { pathname } = useLocation();
  return <p>landed at {pathname}</p>;
}

function currentOrganization(
  data: { id: string; name: string; kind: "HUB" | "ENTERPRISE" } | undefined,
  isError = false,
) {
  mockUseCurrentOrganization.mockReturnValue({ data, isError } as never);
}

function renderRoot() {
  const { RootRedirect } = cloudEdition;
  return render(
    <MemoryRouter initialEntries={["/"]}>
      <Routes>
        <Route path="/" element={<RootRedirect />} />
        <Route path="*" element={<Landed />} />
      </Routes>
    </MemoryRouter>,
  );
}

afterEach(signOutOfTest);

describe("the Cloud's root redirect", () => {
  it("sends a session with no organization to the Discover lobby", () => {
    // given
    signInOrgless();
    currentOrganization(undefined);

    // when
    renderRoot();

    // then
    expect(screen.getByText("landed at /discover")).toBeInTheDocument();
  });

  it("lands a hub session in its one community", () => {
    // given
    signInScopedTo("rust-hub");
    currentOrganization({ id: "rust-hub", name: "Rust", kind: "HUB" });

    // when
    renderRoot();

    // then
    expect(
      screen.getByText("landed at /communities/rust-hub"),
    ).toBeInTheDocument();
  });

  it("lands an enterprise session on the communities list", () => {
    // given
    signInScopedTo("acme");
    currentOrganization({ id: "acme", name: "Acme", kind: "ENTERPRISE" });

    // when
    renderRoot();

    // then
    expect(screen.getByText("landed at /communities")).toBeInTheDocument();
  });

  it("falls back to the communities list when the organization cannot be read", () => {
    // given
    signInScopedTo("acme");
    currentOrganization(undefined, true);

    // when
    renderRoot();

    // then
    expect(screen.getByText("landed at /communities")).toBeInTheDocument();
  });

  it("holds the render while the organization loads", () => {
    // given
    signInScopedTo("acme");
    currentOrganization(undefined);

    // when
    const { container } = renderRoot();

    // then
    expect(container).toBeEmptyDOMElement();
  });
});

function memberships(
  data:
    | ReadonlyArray<{ id: string; name: string; kind: "HUB" | "ENTERPRISE" }>
    | undefined,
) {
  mockUseMyOrganizations.mockReturnValue({ data, isError: false });
}

function renderGateAt(path: string) {
  const { ShellGate } = cloudEdition;
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route
          path="/communities/:slug/*"
          element={
            <ShellGate>
              <p>held page</p>
            </ShellGate>
          }
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("the Cloud's shell gate", () => {
  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    signinRedirect.mockClear();
    mockUseMyOrganizations.mockClear();
  });

  it("enters the sole organization and comes back to the same link", () => {
    // given
    signInOrgless();
    memberships([{ id: "acme", name: "Acme", kind: "ENTERPRISE" }]);

    // when
    renderGateAt("/communities/guild/schedule?week=2#today");

    // then
    expect(screen.getByText("Signing in…")).toBeInTheDocument();
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/communities/guild/schedule?week=2#today" },
    });
  });

  it("prefers the organization the link names", () => {
    // given
    signInOrgless();
    memberships([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "rust-hub", name: "Rust", kind: "HUB" },
    ]);

    // when
    renderGateAt("/communities/rust-hub");

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:rust-hub",
      state: { returnTo: "/communities/rust-hub" },
    });
  });

  it("prefers the organization a mail link names over the one its slug names", () => {
    // given
    signInOrgless();
    memberships([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "rust-hub", name: "Rust", kind: "HUB" },
    ]);

    // when
    renderGateAt("/communities/rust-hub?org=acme");

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/communities/rust-hub?org=acme" },
    });
  });

  it("holds the page while the memberships load", () => {
    // given
    signInOrgless();
    memberships(undefined);

    // when
    renderGateAt("/communities/guild");

    // then
    expect(screen.getByText("Signing in…")).toBeInTheDocument();
    expect(screen.queryByText("held page")).not.toBeInTheDocument();
  });

  it("renders what it holds when there is no organization to enter", () => {
    // given
    signInOrgless();
    memberships([]);

    // when
    renderGateAt("/communities/guild");

    // then
    expect(screen.getByText("held page")).toBeInTheDocument();
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("renders what it holds for a session that has an organization, asking nothing", () => {
    // given
    signInScopedTo("acme");
    memberships(undefined);

    // when
    renderGateAt("/communities/guild");

    // then
    expect(screen.getByText("held page")).toBeInTheDocument();
    expect(mockUseMyOrganizations).toHaveBeenCalledWith({ enabled: false });
  });
});

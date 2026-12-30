import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { activeOrganizationId } from "@/auth/active-organization";
import { useAuth } from "@/auth/session";
import { getAccessToken } from "@/auth/token";
import { useAccessMe } from "@/features/admin/api/use-access-me";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import type { AccessMe } from "@/features/admin/domain/access";
import type { MyOrganization } from "@/features/admin/domain/my-organization";

import { MembershipList } from "./MembershipList";

vi.mock("@/auth/session", () => ({ useAuth: vi.fn() }));
vi.mock("@/auth/token", () => ({ getAccessToken: vi.fn() }));
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("@/features/admin/api/use-access-me", () => ({
  useAccessMe: vi.fn(),
}));
vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, activeOrganizationId: vi.fn() };
});

const mockUseAuth = vi.mocked(useAuth);
const mockGetAccessToken = vi.mocked(getAccessToken);
const mockUseMyOrganizations = vi.mocked(useMyOrganizations);
const mockUseAccessMe = vi.mocked(useAccessMe);
const mockActiveOrganizationId = vi.mocked(activeOrganizationId);

function withQueryClient({ children }: Readonly<{ children: ReactNode }>) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

function stubOrganizations(orgs: ReadonlyArray<Partial<MyOrganization>>) {
  mockUseMyOrganizations.mockReturnValue({
    data: orgs,
  } as unknown as ReturnType<typeof useMyOrganizations>);
}

function stubActiveOrganization(id: string | undefined) {
  mockActiveOrganizationId.mockReturnValue(id);
}

function stubAccessMe(accessMe: AccessMe | undefined) {
  mockUseAccessMe.mockReturnValue({
    data: accessMe,
  } as unknown as ReturnType<typeof useAccessMe>);
}

beforeEach(() => {
  vi.clearAllMocks();
  // No access_token on the mocked auth object: the component must source the
  // token through the getAccessToken() seam, not auth.user?.access_token.
  mockUseAuth.mockReturnValue({
    user: { profile: {} },
    signinRedirect: vi.fn(),
  } as unknown as ReturnType<typeof useAuth>);
  mockGetAccessToken.mockReturnValue("seam-token");
  stubAccessMe(undefined);
});

describe("MembershipList", () => {
  it("marks exactly one organization current and offers a switch on the rest", () => {
    stubOrganizations([
      { id: "acme", name: "Acme Corp", kind: "ENTERPRISE" },
      { id: "guild", name: "Backend Guild", kind: "HUB" },
    ]);
    stubActiveOrganization("acme");

    render(<MembershipList returnTo="/" />, { wrapper: withQueryClient });

    expect(screen.getAllByText("Current")).toHaveLength(1);
    expect(screen.getByRole("button", { name: /switch/i })).toBeInTheDocument();
    // Proves the seam, not auth.user?.access_token (absent on the mock), sources the token.
    expect(mockActiveOrganizationId).toHaveBeenCalledWith("seam-token");
  });

  it("renders nothing for an identity that belongs to no organization", () => {
    stubOrganizations([]);

    const { container } = render(<MembershipList returnTo="/" />, {
      wrapper: withQueryClient,
    });

    expect(container).toBeEmptyDOMElement();
  });

  it("renders nothing while membership is loading", () => {
    mockUseMyOrganizations.mockReturnValue({
      data: undefined,
    } as unknown as ReturnType<typeof useMyOrganizations>);

    const { container } = render(<MembershipList returnTo="/" />, {
      wrapper: withQueryClient,
    });

    expect(container).toBeEmptyDOMElement();
  });

  it("names the role held in the current organization, on that row alone", async () => {
    stubOrganizations([
      { id: "acme", name: "Acme Corp", kind: "ENTERPRISE" },
      { id: "guild", name: "Backend Guild", kind: "HUB" },
    ]);
    stubActiveOrganization("acme");
    stubAccessMe({ permissions: [], roles: [{ id: 30, name: "Admin" }] });

    render(<MembershipList returnTo="/" />, { wrapper: withQueryClient });

    const currentRow = screen.getByText("Acme Corp").closest("div");
    const otherRow = screen.getByText("Backend Guild").closest("div");
    expect(currentRow).not.toBeNull();
    expect(otherRow).not.toBeNull();
    expect(
      await within(currentRow as HTMLElement).findByText("Admin"),
    ).toBeInTheDocument();
    // Positive anchor: the other row still rendered its switch, it just carries no role.
    expect(
      within(otherRow as HTMLElement).getByRole("button", { name: /switch/i }),
    ).toBeInTheDocument();
    expect(
      within(otherRow as HTMLElement).queryByText("Admin"),
    ).not.toBeInTheDocument();
  });

  it("names the baseline role when no role is bound, tinted like any other chip", async () => {
    stubOrganizations([{ id: "acme", name: "Acme Corp", kind: "ENTERPRISE" }]);
    stubActiveOrganization("acme");
    stubAccessMe({ permissions: [], roles: [] });

    render(<MembershipList returnTo="/" />, { wrapper: withQueryClient });

    // There is no binding and so no id: the chip is keyed off 0, outside the id space.
    const chip = await screen.findByText("Member");
    expect(chip).toBeInTheDocument();
    expect(chip.style.getPropertyValue("--k")).not.toBe("");
  });

  it("never claims group provenance for the role chip", async () => {
    stubOrganizations([{ id: "acme", name: "Acme Corp", kind: "ENTERPRISE" }]);
    stubActiveOrganization("acme");
    stubAccessMe({ permissions: [], roles: [{ id: 30, name: "Admin" }] });

    render(<MembershipList returnTo="/" />, { wrapper: withQueryClient });

    expect(await screen.findByText("Admin")).toBeInTheDocument();
    expect(screen.queryByText(/via group/i)).not.toBeInTheDocument();
  });

  it("shows no role chip while the roles query is still in flight", () => {
    stubOrganizations([{ id: "acme", name: "Acme Corp", kind: "ENTERPRISE" }]);
    stubActiveOrganization("acme");
    stubAccessMe(undefined);

    render(<MembershipList returnTo="/" />, { wrapper: withQueryClient });

    expect(screen.queryByText("Member")).not.toBeInTheDocument();
    // Positive anchor: the row itself rendered, only the roles query is pending.
    expect(screen.getByText("Current")).toBeInTheDocument();
  });

  it("shows the role chip once the in-flight roles query resolves", () => {
    stubOrganizations([{ id: "acme", name: "Acme Corp", kind: "ENTERPRISE" }]);
    stubActiveOrganization("acme");
    stubAccessMe(undefined);

    const { rerender } = render(<MembershipList returnTo="/" />, {
      wrapper: withQueryClient,
    });

    expect(screen.queryByText("Member")).not.toBeInTheDocument();

    stubAccessMe({ permissions: [], roles: [] });
    rerender(<MembershipList returnTo="/" />);

    expect(screen.getByText("Member")).toBeInTheDocument();
  });
});

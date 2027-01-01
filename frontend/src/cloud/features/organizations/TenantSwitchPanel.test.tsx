import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  activeOrganizationId,
  organizationScope,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { renderInEdition } from "@/cloud/edition.test-helpers";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { TenantSettingsPage } from "@/features/admin/ui/TenantSettingsPage";

const signinRedirect = vi.fn();
vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("@/auth/token", async (importActual) => ({
  ...(await importActual<typeof import("@/auth/token")>()),
  getAccessToken: vi.fn(),
}));
vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, activeOrganizationId: vi.fn() };
});

const { rights } = vi.hoisted(() => ({ rights: { ownsAccount: false } }));
vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: rights }),
}));
vi.mock("@/cloud/features/companies/api/use-company", () => ({
  useCompany: () => ({ data: undefined }),
  useIsOwner: () => false,
}));

const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);
const mockUseMyOrganizations = vi.mocked(useMyOrganizations);
const mockActiveOrganizationId = vi.mocked(activeOrganizationId);

function mockOrg(
  kind: "ENTERPRISE" | "HUB",
  id = "acme",
  name = "Acme",
  memberCount?: number,
) {
  mockUseCurrentOrganization.mockReturnValue({
    data: { id, name, kind, memberCount },
  } as never);
}

function mockOrgs(
  orgs: ReadonlyArray<{
    id: string;
    name: string;
    badgeUrl?: string | null;
    accentColor?: string | null;
    kind?: "HUB" | "ENTERPRISE" | null;
  }>,
) {
  mockUseMyOrganizations.mockReturnValue({ data: orgs } as never);
}

function renderPage() {
  const queryClient = new QueryClient();
  return renderInEdition(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={["/"]}>
        <Routes>
          <Route path="/" element={<TenantSettingsPage />} />
          <Route path="/discover" element={<p>discover page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  rights.ownsAccount = false;
  signinRedirect.mockResolvedValue(undefined);
  mockActiveOrganizationId.mockReturnValue(undefined);
});

describe("TenantSettingsPage switch section", () => {
  it("is absent entirely when the member belongs to only this one tenant", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([{ id: "acme", name: "Acme", kind: "ENTERPRISE" }]);
    renderPage();
    expect(
      screen.queryByRole("heading", { name: "Organizations" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Communities" }),
    ).not.toBeInTheDocument();
  });

  it("lists every other tenant, excluding the current one, under Organizations", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "globex", name: "Globex", kind: "ENTERPRISE" },
      { id: "initech", name: "Initech", kind: "ENTERPRISE" },
    ]);
    renderPage();
    expect(
      screen.getByRole("heading", { name: "Organizations" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Globex")).toBeInTheDocument();
    expect(screen.getByText("Initech")).toBeInTheDocument();
    // The hero already states the current tenant; the switch groups must not repeat it.
    const heroName = screen.getAllByText("Acme");
    expect(heroName).toHaveLength(1);
  });

  it("shows both headings, Communities first, when the current tenant is a hub", () => {
    mockOrg("HUB", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "HUB" },
      { id: "globex", name: "Globex", kind: "ENTERPRISE" },
      { id: "rust", name: "Rust", kind: "HUB" },
    ]);
    renderPage();
    const headings = screen.getAllByRole("heading", {
      name: /^(Communities|Organizations)$/,
    });
    expect(headings.map((h) => h.textContent)).toEqual([
      "Communities",
      "Organizations",
    ]);
    expect(screen.getByText("Rust")).toBeInTheDocument();
    expect(screen.getByText("Globex")).toBeInTheDocument();
  });

  it("shows both headings, Organizations first, when the current tenant is an enterprise", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "globex", name: "Globex", kind: "ENTERPRISE" },
      { id: "rust", name: "Rust", kind: "HUB" },
    ]);
    renderPage();
    const headings = screen.getAllByRole("heading", {
      name: /^(Communities|Organizations)$/,
    });
    expect(headings.map((h) => h.textContent)).toEqual([
      "Organizations",
      "Communities",
    ]);
  });

  it("shows exactly one heading when every other tenant shares one kind", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "rust", name: "Rust", kind: "HUB" },
      { id: "clojure", name: "Clojure", kind: "HUB" },
    ]);
    renderPage();
    expect(
      screen.getByRole("heading", { name: "Communities" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Organizations" }),
    ).not.toBeInTheDocument();
  });

  it("groups a null-kind row with Organizations", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "mystery", name: "Mystery", kind: null },
    ]);
    renderPage();
    const heading = screen.getByRole("heading", { name: "Organizations" });
    expect(heading.parentElement).not.toBeNull();
    const group = within(heading.parentElement as HTMLElement);
    expect(group.getByText("Mystery")).toBeInTheDocument();
  });

  it("switches via the same mechanism as the chip: persist then re-authorize", async () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "globex", name: "Globex", kind: "ENTERPRISE" },
    ]);
    renderPage();

    await user.click(screen.getByRole("button", { name: /globex/i }));

    expect(signinRedirect).toHaveBeenCalledWith({
      scope: organizationScope("globex"),
      state: { returnTo: "/" },
    });
    expect(storedActiveOrganizationId()).toBe("globex");
  });
});

describe("TenantSettingsPage discover/create actions", () => {
  it("offers Discover and Create for a hub", async () => {
    mockOrg("HUB", "acme", "Acme");
    mockOrgs([{ id: "acme", name: "Acme" }]);
    renderPage();

    expect(
      screen.getByRole("button", { name: /discover communities/i }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Create" }));
    expect(
      screen.getByRole("dialog", { name: "Start something" }),
    ).toBeInTheDocument();
  });

  it("navigates to /discover", async () => {
    mockOrg("HUB", "acme", "Acme");
    mockOrgs([{ id: "acme", name: "Acme" }]);
    renderPage();

    await user.click(
      screen.getByRole("button", { name: /discover communities/i }),
    );
    expect(screen.getByText("discover page")).toBeInTheDocument();
  });

  it("offers both inside a company to somebody who owns the account", () => {
    rights.ownsAccount = true;
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([{ id: "acme", name: "Acme" }]);
    renderPage();

    expect(
      screen.getByRole("button", { name: /discover communities/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Create" })).toBeInTheDocument();
  });

  it("offers neither to an account of the company", () => {
    mockOrg("ENTERPRISE", "acme", "Acme");
    mockOrgs([{ id: "acme", name: "Acme" }]);
    renderPage();

    expect(
      screen.queryByRole("button", { name: /discover communities/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Create" }),
    ).not.toBeInTheDocument();
  });
});

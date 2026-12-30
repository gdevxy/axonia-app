import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import { ConsentOrganization } from "@/features/agent/ui/ConsentOrganization";
import { AccountProfilePage } from "@/features/identity/ui/AccountProfilePage";

const mockEnterOrganization = vi.fn();
vi.mock("@/auth/enter-organization", () => ({
  enterOrganization: (...args: unknown[]) => {
    mockEnterOrganization(...args);
  },
}));
const mockOrganizations = vi.fn();
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({ data: mockOrganizations() as unknown }),
}));
vi.mock("@/features/admin/api/use-access-me", () => ({
  useAccessMe: () => ({ data: undefined }),
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: {
      id: "alice",
      displayName: "Alice Anderson",
      memberStatus: "PRESENT",
      avatarIsOwn: false,
      timeZoneIsOwn: false,
    },
  }),
}));
vi.mock("@/features/expertise/api/use-self-view", () => ({
  useSelfView: () => ({ data: undefined }),
}));
vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));
const mockActiveId = vi.fn<() => string | undefined>();
vi.mock("@/auth/active-organization", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  activeOrganizationId: () => mockActiveId(),
}));

function At({
  path,
  children,
}: Readonly<{ path: string; children: ReactNode }>) {
  return (
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>{children}</MemoryRouter>
    </QueryClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  mockActiveId.mockReturnValue("default");
  mockOrganizations.mockReturnValue([
    { id: "default", name: "Axonia" },
    { id: "acme", name: "Acme" },
  ]);
});

describe("the Cloud's organization picker on the consent page", () => {
  it("switching organization returns to this consent URL", async () => {
    const user = userEvent.setup({ delay: null });
    renderInEdition(
      <At path="/oauth/authorize?client_id=x&state=a%26b">
        <ConsentOrganization />
      </At>,
    );

    await user.click(screen.getByRole("button", { name: /organization/i }));
    await user.click(await screen.findByRole("option", { name: "Acme" }));

    expect(mockEnterOrganization).toHaveBeenCalledWith(
      expect.anything(),
      "acme",
      "/oauth/authorize?client_id=x&state=a%26b",
    );
  });

  it("offers the only organization when the token holds none", async () => {
    const user = userEvent.setup({ delay: null });
    mockActiveId.mockReturnValue(undefined);
    mockOrganizations.mockReturnValue([{ id: "default", name: "Axonia" }]);
    renderInEdition(
      <At path="/oauth/authorize?client_id=x">
        <ConsentOrganization />
      </At>,
    );

    const choice = screen.getByRole("button", { name: /organization/i });
    expect(choice).toHaveTextContent("Choose an organization");
    await user.click(choice);
    await user.click(await screen.findByRole("option", { name: "Axonia" }));

    expect(mockEnterOrganization).toHaveBeenCalledWith(
      expect.anything(),
      "default",
      "/oauth/authorize?client_id=x",
    );
  });

  it("does not sign in again when the current organization is picked", async () => {
    const user = userEvent.setup({ delay: null });
    renderInEdition(
      <At path="/oauth/authorize?client_id=x">
        <ConsentOrganization />
      </At>,
    );

    await user.click(screen.getByRole("button", { name: /organization/i }));
    await user.click(await screen.findByRole("option", { name: "Axonia" }));

    expect(mockEnterOrganization).not.toHaveBeenCalled();
  });
});

describe("the Cloud's organization picker on the account page", () => {
  it("lists every membership, the current one marked and the rest switchable to the root", async () => {
    const user = userEvent.setup({ delay: null });
    renderInEdition(
      <At path="/settings/account/profile">
        <AccountProfilePage />
      </At>,
    );

    expect(
      screen.getByRole("heading", { name: "Organizations" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Current")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Switch" }));

    expect(mockEnterOrganization).toHaveBeenCalledWith(
      expect.anything(),
      "acme",
      "/",
    );
  });
});

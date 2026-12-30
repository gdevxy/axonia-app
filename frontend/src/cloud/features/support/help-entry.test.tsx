import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { DocsShell } from "@/features/docs/ui/DocsShell";
import { useMe } from "@/features/identity/api/use-me";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { permissionState } from "@/test/permissions";
import { ThemeProvider } from "@/theme/ThemeProvider";

// The Cloud's help entry, read by the open account menu and the docs shell.

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signoutRedirect: vi.fn(),
  }),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: undefined }),
}));

const mockUsePermissions = vi.mocked(usePermissions);

const alice = {
  id: "sub-1",
  displayName: "Alice Anderson",
  email: "alice@axonia.dev",
};

function Providers({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <ThemeProvider>
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>{children}</MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>
  );
}

function renderMenu() {
  vi.mocked(useMe).mockReturnValue({ data: alice } as unknown as ReturnType<
    typeof useMe
  >);
  renderInEdition(
    <Providers>
      <AccountMenu />
    </Providers>,
  );
}

beforeEach(() => {
  mockUsePermissions.mockReturnValue(permissionState(() => true));
});

describe("AccountMenu support", () => {
  it("offers Support in every session", async () => {
    const user = userEvent.setup({ delay: null });
    renderMenu();

    await user.click(screen.getByRole("button", { name: /account/i }));

    expect(
      screen.getByRole("menuitem", { name: /support/i }),
    ).toBeInTheDocument();
  });

  it("opens the report dialog on the route chooser", async () => {
    const user = userEvent.setup({ delay: null });
    renderMenu();

    await user.click(screen.getByRole("button", { name: /account/i }));
    await user.click(screen.getByRole("menuitem", { name: /support/i }));

    expect(
      await screen.findByRole("button", { name: /report something broken/i }),
    ).toBeInTheDocument();
  });

  it("carries Documentation and Support, not Get help", async () => {
    const user = userEvent.setup({ delay: null });
    renderMenu();
    await user.click(screen.getByRole("button", { name: "Account" }));
    expect(
      screen.getByRole("menuitem", { name: /Documentation/ }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("menuitem", { name: /Support/ }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /Get help/ })).toBeNull();
  });
});

describe("DocsShell support", () => {
  it("offers Get help at the foot of the docs nav and opens the report dialog", async () => {
    const user = userEvent.setup({ delay: null });
    renderInEdition(
      <ThemeProvider>
        <QueryClientProvider client={new QueryClient()}>
          <MemoryRouter initialEntries={["/docs/agent-overview"]}>
            <Routes>
              <Route path="/docs" element={<DocsShell />}>
                <Route path=":slug" element={<p>page</p>} />
              </Route>
            </Routes>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>,
    );

    await user.click(screen.getByRole("button", { name: "Get help" }));

    expect(
      await screen.findByRole("button", { name: /report something broken/i }),
    ).toBeInTheDocument();
  });
});

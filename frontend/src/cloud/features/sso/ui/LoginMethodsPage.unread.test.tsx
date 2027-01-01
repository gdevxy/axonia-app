import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import { LoginMethodsPage } from "@/cloud/features/sso/ui/LoginMethodsPage";
import { usePermissions } from "@/features/admin/api/use-permissions";

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: vi.fn(),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));
vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
}));
vi.mock("@/cloud/features/companies/ui/InviteLinksSwitch", () => ({
  InviteLinksSwitch: () => null,
}));

describe("LoginMethodsPage when the connections cannot be read", () => {
  /**
   * An unread list rendered as an empty one invites a second connection for an Organization that already
   * has one, and the two then collide on the domain each declares. The list has no other way to say so:
   * nothing sets `throwOnError`, so a refused response reaches the page as absent data.
   */
  it("says so rather than showing the empty state or offering to add", () => {
    // given
    vi.mocked(useSsoConnections).mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    } as never);
    vi.mocked(usePermissions).mockReturnValue({ can: () => true } as never);

    // when
    render(
      <MemoryRouter>
        <LoginMethodsPage />
      </MemoryRouter>,
    );

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the company login.",
    );
    expect(screen.queryByText(/no sso connections/i)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Add connection" }),
    ).not.toBeInTheDocument();
  });

  it("offers no connection to add before the list has answered", () => {
    // given
    vi.mocked(useSsoConnections).mockReturnValue({
      data: undefined,
      isPending: true,
      isError: false,
      errorUpdateCount: 0,
      isFetching: true,
      refetch: vi.fn(),
    } as never);
    vi.mocked(usePermissions).mockReturnValue({ can: () => true } as never);

    // when
    render(
      <MemoryRouter>
        <LoginMethodsPage />
      </MemoryRouter>,
    );

    // then
    expect(screen.getByText("Loading…")).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Add connection" }),
    ).not.toBeInTheDocument();
  });

  it("stays on the failure while asking again, never loading", () => {
    // given
    vi.mocked(useSsoConnections).mockReturnValue({
      data: undefined,
      isPending: true,
      isError: false,
      errorUpdateCount: 1,
      isFetching: true,
      refetch: vi.fn(),
    } as never);
    vi.mocked(usePermissions).mockReturnValue({ can: () => true } as never);

    // when
    render(
      <MemoryRouter>
        <LoginMethodsPage />
      </MemoryRouter>,
    );

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the company login.",
    );
    expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
  });
});

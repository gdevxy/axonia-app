import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { MembershipSelect } from "@/cloud/features/organizations/MembershipSelect";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("@/auth/session", () => ({ useAuth: () => ({}) }));

const mockOrganizations = vi.mocked(useMyOrganizations);

beforeEach(() => {
  vi.clearAllMocks();
});

describe("MembershipSelect", () => {
  it("says the organizations are loading, and opens no list until they are", () => {
    // given
    mockOrganizations.mockReturnValue({
      data: undefined,
      errorUpdateCount: 0,
    } as never);

    // when
    render(<MembershipSelect returnTo="/communities" />);

    // then
    const trigger = screen.getByRole("button", { name: /organization/i });
    expect(trigger).toHaveTextContent("Loading…");
    expect(trigger).toBeDisabled();
  });

  it("says the organizations could not load, in place of the list", () => {
    // given
    mockOrganizations.mockReturnValue({
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    } as never);

    // when
    render(<MembershipSelect returnTo="/communities" />);

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the organizations.",
    );
  });
});

import { QueryClient } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useEffect } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpAdminGateway } from "@/features/admin/adapters/http-admin-gateway";
import { adminKeys } from "@/features/admin/api/query-keys";
import type { AdminUser } from "@/features/admin/domain/admin-user";
import { UsersPage } from "@/features/admin/ui/UsersPage";
import { ApiError } from "@/lib/api-client";
import { openSlots } from "@/open-slots";
import { inEdition } from "@/test/edition-fixtures";
import { permissionState } from "@/test/permissions";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/admin/adapters/http-admin-gateway", () => ({
  httpAdminGateway: {
    listUsers: vi.fn(),
    listRoles: vi.fn(),
    grantRole: vi.fn(),
  },
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => permissionState(() => true),
}));
vi.mock("@/features/admin/api/use-held-permissions", () => ({
  useHeldPermissions: () => new Set(),
}));
vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: () => ({ data: undefined }),
}));

const gateway = vi.mocked(httpAdminGateway);
const readStanding = vi.fn();

const ENDED =
  "This person's membership has ended. A role can be granted once they are back.";

const BOB: AdminUser = {
  userId: "bob",
  displayName: "Bob Lee",
  email: null,
  joinedAt: null,
  lastActiveAt: null,
  memberStatus: "PRESENT",
  signedIn: true,
  effectiveRoles: [],
};

function serveBob(memberStatus: AdminUser["memberStatus"]) {
  gateway.listUsers.mockResolvedValue({
    content: [{ ...BOB, memberStatus }],
    totalElements: 1,
    totalPages: 1,
    number: 0,
    size: 20,
  });
}

function MemberRemoval() {
  useEffect(() => {
    readStanding();
  }, []);
  return <p>the membership</p>;
}

async function grantAuditorToBob() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const Edition = inEdition({ ...openSlots, MemberRemoval });
  render(
    <Edition>
      <UsersPage />
    </Edition>,
    inQueryClient(client),
  );
  await userEvent.click(await screen.findByText("Bob Lee"));
  const drawer = within(await screen.findByRole("dialog"));
  await userEvent.click(
    await drawer.findByRole("button", { name: /choose a role/i }),
  );
  await userEvent.click(screen.getByRole("option", { name: "Auditor" }));
  await userEvent.click(drawer.getByRole("button", { name: "Grant role" }));
  return { client, drawer };
}

beforeEach(() => {
  vi.clearAllMocks();
  serveBob("PRESENT");
  gateway.listRoles.mockResolvedValue([
    {
      id: 1,
      name: "Auditor",
      description: null,
      system: false,
      permissions: [],
    },
  ]);
});

describe("UsersPage, when a role is refused", () => {
  it("says the person is out and stops showing them as present", async () => {
    // given
    gateway.grantRole.mockImplementation(() => {
      serveBob("DEACTIVATED");
      return Promise.reject(new ApiError(409, ENDED, "not_a_member"));
    });

    // when
    const { drawer } = await grantAuditorToBob();

    // then
    await waitFor(() =>
      expect(
        drawer.queryByRole("button", { name: "Grant role" }),
      ).not.toBeInTheDocument(),
    );
    expect(drawer.getByRole("alert")).toHaveTextContent(ENDED);
    expect(readStanding).toHaveBeenCalledTimes(2);
  });

  it("offers a role again, without the old refusal, once the person is back", async () => {
    // given
    gateway.grantRole.mockImplementation(() => {
      serveBob("DEACTIVATED");
      return Promise.reject(new ApiError(409, ENDED, "not_a_member"));
    });
    const { client, drawer } = await grantAuditorToBob();
    await waitFor(() =>
      expect(
        drawer.queryByRole("button", { name: "Grant role" }),
      ).not.toBeInTheDocument(),
    );
    serveBob("PRESENT");

    // when
    await client.invalidateQueries({ queryKey: adminKeys.all });

    // then
    expect(
      await drawer.findByRole("button", { name: "Grant role" }),
    ).toBeInTheDocument();
    expect(drawer.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("reads nothing again after any other refusal", async () => {
    // given
    gateway.grantRole.mockRejectedValue(
      new ApiError(409, "Already holds the role.", "role_already_bound"),
    );

    // when
    const { drawer } = await grantAuditorToBob();

    // then
    expect(await drawer.findByRole("alert")).toHaveTextContent(
      "Already holds the role.",
    );
    expect(gateway.listUsers).toHaveBeenCalledOnce();
  });
});

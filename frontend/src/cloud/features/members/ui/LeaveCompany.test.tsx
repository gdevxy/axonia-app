import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { ApiError } from "@/lib/api-client";
import { renderInQueryClient } from "@/test/query-client";

import { httpMembersGateway } from "../adapters/http-members-gateway";
import { LeaveCompany } from "./LeaveCompany";

const signinRedirect = vi.hoisted(() => vi.fn(() => Promise.resolve()));

vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("../adapters/http-members-gateway", () => ({
  httpMembersGateway: { leave: vi.fn() },
}));

const leave = vi.mocked(httpMembersGateway.leave);

function currentlyIn(kind: "ENTERPRISE" | "HUB") {
  vi.mocked(useCurrentOrganization).mockReturnValue({
    data: { id: "northwind", name: "Northwind", kind },
  } as never);
}

async function openConfirmation() {
  await userEvent.click(
    screen.getByRole("button", { name: "Leave this company" }),
  );
  return screen.findByRole("alertdialog", { name: "Leave Northwind?" });
}

beforeEach(() => {
  vi.clearAllMocks();
  currentlyIn("ENTERPRISE");
  leave.mockResolvedValue(undefined);
  setStoredActiveOrganizationId("northwind");
});

afterEach(() => localStorage.clear());

describe("LeaveCompany", () => {
  it("asks first, and says what ends, what stays and what leads back", async () => {
    // given
    renderInQueryClient(<LeaveCompany />);

    // when
    const confirmation = await openConfirmation();

    // then
    expect(confirmation).toHaveTextContent(
      "Access ends at once. Contributions stay. An invite link or an Owner can bring this account back.",
    );
    expect(leave).not.toHaveBeenCalled();
  });

  it("leaves, forgets the company and signs in without it", async () => {
    // given
    renderInQueryClient(<LeaveCompany />);
    await openConfirmation();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Leave" }));

    // then
    expect(leave).toHaveBeenCalledOnce();
    expect(storedActiveOrganizationId()).toBeUndefined();
    expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
      scope: "openid profile email",
      state: { returnTo: "/" },
    });
  });

  it.each([
    [
      "last_owner",
      "The last Owner cannot leave. Another Owner is needed first.",
    ],
    [
      "managed_by_directory",
      "Managed by directory sync. Leaving happens in the directory.",
    ],
  ])("stays put and gives the reason for %s", async (code, reason) => {
    // given
    leave.mockRejectedValue(new ApiError(409, "x", code));
    renderInQueryClient(<LeaveCompany />);
    await openConfirmation();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Leave" }));

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(reason);
    expect(signinRedirect).not.toHaveBeenCalled();
    expect(storedActiveOrganizationId()).toBe("northwind");
  });

  it("is not offered in a community that is left from its own menu", () => {
    // given
    currentlyIn("HUB");

    // when
    const { container } = renderInQueryClient(<LeaveCompany />);

    // then
    expect(container).toBeEmptyDOMElement();
  });
});

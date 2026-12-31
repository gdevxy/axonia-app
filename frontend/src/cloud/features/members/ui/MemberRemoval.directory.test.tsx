import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api-client";
import { renderInQueryClient } from "@/test/query-client";

import { httpMembersGateway } from "../adapters/http-members-gateway";
import type { MembershipStanding } from "../domain/membership-standing";
import { MemberRemoval } from "./MemberRemoval";

vi.mock("../adapters/http-members-gateway", () => ({
  httpMembersGateway: { standing: vi.fn(), letBackIn: vi.fn() },
}));

const gateway = vi.mocked(httpMembersGateway);

function standing(state: MembershipStanding["state"], directoryManaged = true) {
  gateway.standing.mockResolvedValue({
    state,
    directoryManaged,
    lastOwner: false,
    resettableInvites: false,
  });
}

describe("MemberRemoval, for somebody a directory manages", () => {
  it("offers no button for somebody the directory switched off", async () => {
    // given
    standing("SWITCHED_OFF");

    // when
    renderInQueryClient(<MemberRemoval userId="bob" name="Bob Lee" />);

    // then
    expect(
      await screen.findByText("Switched off in the directory."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  it("lets an Owner decide once no directory does", async () => {
    // given
    standing("SWITCHED_OFF", false);
    gateway.letBackIn.mockResolvedValue(undefined);
    renderInQueryClient(<MemberRemoval userId="bob" name="Bob Lee" />);

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Let back in" }),
    );

    // then
    expect(
      screen.getByText("Switched off in the directory."),
    ).toBeInTheDocument();
    expect(gateway.letBackIn).toHaveBeenCalledWith("bob");
  });

  it("says where somebody is switched on who cannot be let back in", async () => {
    // given
    standing("REMOVED");
    gateway.letBackIn.mockRejectedValue(
      new ApiError(409, "x", "managed_by_directory"),
    );
    renderInQueryClient(<MemberRemoval userId="bob" name="Bob Lee" />);

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Let back in" }),
    );

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Switched off in the directory. Switching on happens there.",
    );
  });
});

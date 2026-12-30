import { QueryClient } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { hubKeys } from "@/cloud/features/hubs/api/query-keys";
import { adminKeys } from "@/features/admin/api/query-keys";
import { communityKeys } from "@/features/community/api/query-keys";
import { identityKeys } from "@/features/identity/api/query-keys";
import { mentoringKeys } from "@/features/mentoring/api/query-keys";
import { ApiError } from "@/lib/api-client";
import { inQueryClient } from "@/test/query-client";

import { httpMembersGateway } from "../adapters/http-members-gateway";
import type { MembershipStanding } from "../domain/membership-standing";
import { MemberRemoval } from "./MemberRemoval";

vi.mock("../adapters/http-members-gateway", () => ({
  httpMembersGateway: {
    standing: vi.fn(),
    remove: vi.fn(),
    letBackIn: vi.fn(),
    leave: vi.fn(),
  },
}));

const gateway = vi.mocked(httpMembersGateway);

const PRESENT: MembershipStanding = {
  state: "PRESENT",
  directoryManaged: false,
  lastOwner: false,
  resettableInvites: true,
};

function standing(over: Partial<MembershipStanding> = {}) {
  gateway.standing.mockResolvedValue({ ...PRESENT, ...over });
}

function renderRemoval() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  render(<MemberRemoval userId="bob" name="Bob Lee" />, inQueryClient(client));
  return client;
}

async function openConfirmation() {
  await userEvent.click(await screen.findByRole("button", { name: "Remove" }));
  return screen.findByRole("alertdialog", { name: "Remove Bob Lee?" });
}

const confirm = () =>
  userEvent.click(screen.getByRole("button", { name: "Remove" }));

beforeEach(() => {
  vi.clearAllMocks();
  standing();
  gateway.remove.mockResolvedValue(undefined);
  gateway.letBackIn.mockResolvedValue(undefined);
});

describe("MemberRemoval", () => {
  it("resets the link by default", async () => {
    // given
    renderRemoval();
    await openConfirmation();
    expect(
      screen.getByRole("checkbox", { name: "Reset the invite link" }),
    ).toBeChecked();
    standing({ state: "REMOVED" });

    // when
    await confirm();

    // then
    expect(gateway.remove).toHaveBeenCalledExactlyOnceWith({
      userId: "bob",
      resetInvites: true,
    });
    expect(
      await screen.findByRole("button", { name: "Let back in" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("sends no reset when unchecked", async () => {
    // given
    renderRemoval();
    await openConfirmation();
    await userEvent.click(screen.getByRole("checkbox"));

    // when
    await confirm();

    // then
    expect(gateway.remove).toHaveBeenCalledExactlyOnceWith({
      userId: "bob",
      resetInvites: false,
    });
  });

  it("mentions no link where none can be reset, and asks for no reset", async () => {
    // given
    standing({ resettableInvites: false });
    renderRemoval();
    await openConfirmation();
    expect(screen.queryByRole("checkbox")).not.toBeInTheDocument();

    // when
    await confirm();

    // then
    expect(gateway.remove).toHaveBeenCalledExactlyOnceWith({
      userId: "bob",
      resetInvites: false,
    });
  });

  it("names the directory instead of a button", async () => {
    // given
    standing({ directoryManaged: true });

    // when
    renderRemoval();

    // then
    expect(
      await screen.findByText(
        "Managed by directory sync. Removal happens in the directory.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  it("explains the last Owner", async () => {
    // given
    standing({ lastOwner: true });

    // when
    renderRemoval();

    // then
    expect(
      await screen.findByText("The last Owner cannot be removed."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  it.each(["REMOVED", "LEFT"] as const)(
    "lets somebody back in who stands as %s",
    async (state) => {
      // given
      standing({ state });
      renderRemoval();
      const button = await screen.findByRole("button", { name: "Let back in" });
      standing();

      // when
      await userEvent.click(button);

      // then
      expect(gateway.letBackIn).toHaveBeenCalledExactlyOnceWith("bob");
      expect(
        await screen.findByRole("button", { name: "Remove" }),
      ).toBeInTheDocument();
    },
  );

  it("keeps somebody removed whose account is gone, and says why", async () => {
    // given
    standing({ state: "REMOVED" });
    gateway.letBackIn.mockRejectedValue(
      new ApiError(409, "This account no longer exists.", "account_gone"),
    );
    renderRemoval();

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Let back in" }),
    );

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "This account no longer exists, so it cannot be let back in. Somebody who signs up again joins as a new member.",
    );
    expect(screen.getByText("Removed by an Owner.")).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Remove" }),
    ).not.toBeInTheDocument();
  });

  it("keeps the dialog open with the reason after a refusal", async () => {
    // given
    gateway.remove.mockRejectedValue(new ApiError(409, "x", "last_owner"));
    renderRemoval();
    await openConfirmation();

    // when
    await confirm();

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "The last Owner cannot be removed.",
    );
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
  });

  it("removes nobody on Cancel", async () => {
    // given
    renderRemoval();
    await openConfirmation();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Cancel" }));

    // then
    expect(gateway.remove).not.toHaveBeenCalled();
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("says whose call it is to somebody who is not an Owner", async () => {
    // given
    gateway.standing.mockRejectedValue(new ApiError(403, "x", "forbidden"));

    // when
    renderRemoval();

    // then
    expect(
      await screen.findByText("Only an Owner can do this."),
    ).toBeInTheDocument();
  });

  it("offers to ask again after a failed read", async () => {
    // given
    gateway.standing.mockRejectedValue(new ApiError(500, "x"));
    renderRemoval();
    const again = await screen.findByRole("button", { name: "Try again" });
    standing();

    // when
    await userEvent.click(again);

    // then
    expect(
      await screen.findByRole("button", { name: "Remove" }),
    ).toBeInTheDocument();
  });

  it("refreshes everything that shows who belongs", async () => {
    // given
    const client = renderRemoval();
    const follows = [
      adminKeys.users({}),
      adminKeys.myOrganizations(),
      identityKeys.users(["bob"]),
      communityKeys.membersAll("platform"),
      communityKeys.lobby(),
      hubKeys.invites("platform"),
      mentoringKeys.mine(),
    ];
    for (const key of follows) client.setQueryData(key, {});
    await openConfirmation();

    // when
    await confirm();

    // then
    await waitFor(() =>
      expect(
        follows.map((key) => client.getQueryState(key)?.isInvalidated),
      ).toEqual(follows.map(() => true)),
    );
  });
});

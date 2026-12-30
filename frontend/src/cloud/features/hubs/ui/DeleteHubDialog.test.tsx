import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  clearStoredActiveOrganizationId,
  organizationlessScope,
} from "@/auth/active-organization";
import { useDeleteHub } from "@/cloud/features/hubs/api/use-delete-hub";
import { DeleteHubDialog } from "@/cloud/features/hubs/ui/DeleteHubDialog";
import type { Community } from "@/features/community/domain/community";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

const signinRedirect = vi.fn();

vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));

vi.mock("@/cloud/features/hubs/api/use-delete-hub", () => ({
  useDeleteHub: vi.fn(() => ({
    isPending: false,
    error: null,
    mutate: vi.fn(),
  })),
}));

vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, clearStoredActiveOrganizationId: vi.fn() };
});

function firstCallOrder(mockFn: { mock: { invocationCallOrder: number[] } }) {
  const [order] = mockFn.mock.invocationCallOrder;
  expect(order).toBeDefined();
  return order as number;
}

// The slug is the opaque organization id (a ULID), deliberately unlike the
// human-readable name - so these tests prove the confirmation keys on the name,
// not on the id a person could never retype.
const ORG_ID = "01hzq8w2e3r4t5y6u7i8o9p0as";

function renderDialog(onOpenChange = vi.fn(), memberCount = 42) {
  render(
    <DeleteHubDialog
      slug={ORG_ID}
      community={{ name: "Backend Guild", memberCount } as Community}
      isOpen
      onOpenChange={onOpenChange}
    />,
  );
}

describe("DeleteHubDialog", () => {
  it("keeps Delete disabled until the name is typed exactly", async () => {
    // when
    renderDialog();
    const deleteButton = screen.getByRole("button", { name: "Delete" });

    // then - guarded out of the gate
    expect(deleteButton).toBeDisabled();

    // when the opaque id is typed, it must NOT arm the button
    await user.type(screen.getByRole("textbox"), ORG_ID);
    expect(deleteButton).toBeDisabled();
    await user.clear(screen.getByRole("textbox"));

    // when a near-miss of the name is typed
    await user.type(screen.getByRole("textbox"), "Backend Guil");

    // then - still guarded
    expect(deleteButton).toBeDisabled();

    // when the exact name is typed
    await user.type(screen.getByRole("textbox"), "d");

    // then - armed
    expect(deleteButton).toBeEnabled();
  });

  it("deletes the organization by its id once the name matches", async () => {
    // given
    const mutate = vi.fn();
    vi.mocked(useDeleteHub).mockReturnValue({
      isPending: false,
      error: null,
      mutate,
    } as never);

    // when
    renderDialog();
    await user.type(screen.getByRole("textbox"), "Backend Guild");
    await user.click(screen.getByRole("button", { name: "Delete" }));

    // then - confirmation is the name, but the mutation keys on the opaque id
    expect(useDeleteHub).toHaveBeenCalledWith(ORG_ID);
    expect(mutate).toHaveBeenCalledOnce();
    expect(mutate).toHaveBeenCalledWith(
      undefined,
      expect.objectContaining({ onSuccess: expect.any(Function) as unknown }),
    );
  });

  it("clears the stored org, re-authorizes organization-less and closes on success", async () => {
    // given
    const onOpenChange = vi.fn();
    vi.mocked(useDeleteHub).mockReturnValue({
      isPending: false,
      error: null,
      mutate: vi.fn((_vars, opts?: { onSuccess?: () => void }) =>
        opts?.onSuccess?.(),
      ),
    } as never);

    // when
    renderDialog(onOpenChange);
    await user.type(screen.getByRole("textbox"), "Backend Guild");
    await user.click(screen.getByRole("button", { name: "Delete" }));

    // then
    expect(clearStoredActiveOrganizationId).toHaveBeenCalledOnce();
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: organizationlessScope(),
      state: { returnTo: "/" },
    });
    expect(onOpenChange).toHaveBeenCalledWith(false);

    // and - the success handler runs in the exact spec order: close, then
    // clear the stored org, then kick off the re-auth redirect
    const closedOrder = firstCallOrder(onOpenChange);
    const clearedOrder = firstCallOrder(
      vi.mocked(clearStoredActiveOrganizationId),
    );
    const redirectedOrder = firstCallOrder(signinRedirect);

    expect(closedOrder).toBeLessThan(clearedOrder);
    expect(clearedOrder).toBeLessThan(redirectedOrder);
  });

  it("surfaces a failure without closing", () => {
    // given
    const onOpenChange = vi.fn();
    vi.mocked(useDeleteHub).mockReturnValue({
      isPending: false,
      error: new Error("boom"),
      mutate: vi.fn(),
    } as never);

    // when
    renderDialog(onOpenChange);

    // then
    expect(screen.getByRole("alert")).toBeInTheDocument();
    expect(onOpenChange).not.toHaveBeenCalled();
  });

  it("asks to close when Cancel is pressed", async () => {
    // given
    const onOpenChange = vi.fn();

    // when
    renderDialog(onOpenChange);
    await user.click(screen.getByRole("button", { name: "Cancel" }));

    // then
    expect(onOpenChange).toHaveBeenCalledWith(false);
  });

  it("states the member count and that deletion cannot be undone", () => {
    // when
    renderDialog();

    // then
    expect(screen.getByText(/for all 42 members\./)).toBeInTheDocument();
    expect(screen.getByText(/cannot be undone/i)).toBeInTheDocument();
    // the opaque organization id is never shown to the person
    expect(screen.queryByText(new RegExp(ORG_ID))).not.toBeInTheDocument();
  });

  it("names a sole member in the singular", () => {
    // when
    renderDialog(vi.fn(), 1);

    // then
    expect(screen.getByText(/for its only member\./)).toBeInTheDocument();
  });
});

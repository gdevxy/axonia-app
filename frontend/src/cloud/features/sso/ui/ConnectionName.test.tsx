import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectionName } from "@/cloud/features/sso/ui/ConnectionName";

const renameMutate = vi.fn();
const can = vi.fn();

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateConnectionDetails: () => ({
    mutate: renameMutate,
    isPending: false,
  }),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  can.mockReturnValue(true);
  user = userEvent.setup({ delay: null });
});

describe("ConnectionName", () => {
  // Trailing space used to leave the button enabled after a successful save: the comparison read the
  // typed value while the write sent a trimmed one, so the two never agreed the save had landed.
  it("treats a name that only gained whitespace as unchanged", async () => {
    render(
      <ConnectionName connection={ssoConnection({ displayName: "Acme" })} />,
    );

    await user.type(screen.getByRole("textbox", { name: "Name" }), "   ");

    expect(screen.getByRole("button", { name: "Save name" })).toBeDisabled();
  });

  it("sends the trimmed name and carries the declaration across untouched", async () => {
    render(
      <ConnectionName
        connection={ssoConnection({
          id: 3,
          displayName: "Acme",
          emailDomains: ["acme.example"],
        })}
      />,
    );

    await user.type(screen.getByRole("textbox", { name: "Name" }), "  Corp  ");
    await user.click(screen.getByRole("button", { name: "Save name" }));

    expect(renameMutate).toHaveBeenCalledWith(
      {
        id: 3,
        body: { displayName: "Acme  Corp", emailDomains: ["acme.example"] },
      },
      expect.any(Object),
    );
  });

  it("surfaces a refused rename rather than looking as though it landed", async () => {
    renameMutate.mockImplementation(
      (_args: unknown, { onError }: { onError: (e: Error) => void }) => {
        onError(new Error("That name is already taken."));
      },
    );
    render(
      <ConnectionName connection={ssoConnection({ displayName: "Acme" })} />,
    );

    await user.type(screen.getByRole("textbox", { name: "Name" }), " Corp");
    await user.click(screen.getByRole("button", { name: "Save name" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "That name is already taken.",
    );
  });

  it("shows the name as a fact to an administrator who may not write", () => {
    can.mockReturnValue(false);
    render(
      <ConnectionName connection={ssoConnection({ displayName: "Acme" })} />,
    );

    expect(screen.getByText("Acme")).toBeVisible();
    expect(
      screen.queryByRole("textbox", { name: "Name" }),
    ).not.toBeInTheDocument();
  });
});

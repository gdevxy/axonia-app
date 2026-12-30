import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DeleteConnectionAction } from "@/cloud/features/sso/ui/DeleteConnectionAction";

const deleteMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useDeleteSsoConnection: () => ({ mutate: deleteMutate, isPending: false }),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

function renderAction() {
  return render(
    <MemoryRouter initialEntries={["/login-methods/1"]}>
      <Routes>
        <Route
          path="/login-methods/:connectionId"
          element={
            <DeleteConnectionAction
              connection={ssoConnection({ id: 1, displayName: "Acme Okta" })}
            />
          }
        />
        <Route path="/login-methods" element={<p>Login methods index</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

async function openConfirmation() {
  renderAction();
  await user.click(screen.getByRole("button", { name: "Delete" }));
}

async function confirm() {
  await user.click(
    within(screen.getByRole("alertdialog")).getByRole("button", {
      name: "Delete",
    }),
  );
}

describe("DeleteConnectionAction", () => {
  it("names the connection and deletes nothing until it is confirmed", async () => {
    await openConfirmation();

    expect(
      screen.getByRole("alertdialog", { name: "Delete “Acme Okta”?" }),
    ).toBeInTheDocument();
    expect(deleteMutate).not.toHaveBeenCalled();
  });

  it("deletes the connection it was opened for", async () => {
    await openConfirmation();

    await confirm();

    expect(deleteMutate).toHaveBeenCalledWith(1, expect.any(Object));
  });

  // There is no page left to stand on once the connection is gone, so it goes back to the list
  // rather than leaving a route reading a connection that no longer exists.
  it("returns to the index once the connection is gone", async () => {
    deleteMutate.mockImplementation(
      (_id: number, { onSuccess }: { onSuccess: () => void }) => {
        onSuccess();
      },
    );
    await openConfirmation();

    await confirm();

    expect(screen.getByText("Login methods index")).toBeInTheDocument();
  });

  it("surfaces a refused deletion inside the confirmation", async () => {
    deleteMutate.mockImplementation(
      (_id: number, { onError }: { onError: (e: Error) => void }) => {
        onError(new Error("Cannot delete active connection"));
      },
    );
    await openConfirmation();

    await confirm();

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Cannot delete active connection",
    );
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
  });

  it("closes without deleting when the confirmation is cancelled", async () => {
    await openConfirmation();

    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
    expect(deleteMutate).not.toHaveBeenCalled();
  });
});

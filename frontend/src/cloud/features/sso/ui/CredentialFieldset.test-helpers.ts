import { screen } from "@testing-library/react";
import type userEvent from "@testing-library/user-event";

type User = ReturnType<typeof userEvent.setup>;

/**
 * Stating what becomes of the secret, which every OIDC write now costs.
 *
 * Shared by the dialog that first writes a credential and the step that rewrites one, because both
 * are refused without it and a per-file copy is a per-file thing to forget when the control moves.
 */
export async function chooseSecretExpiry(
  user: User,
  option: "Expires on a date" | "Does not expire",
): Promise<void> {
  await user.click(screen.getByRole("button", { name: /secret expiry/i }));
  await user.click(screen.getByRole("option", { name: option }));
}

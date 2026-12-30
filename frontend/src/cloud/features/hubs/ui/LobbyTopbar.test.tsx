import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ThemeProvider } from "@/theme/ThemeProvider";

import { LobbyTopbar } from "./LobbyTopbar";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

// The account menu needs auth + identity wiring that isn't under test here.
vi.mock("@/features/identity/ui/AccountMenu", () => ({
  AccountMenu: () => <div data-testid="account-menu" />,
}));

function topbar(onCreate = vi.fn()) {
  return (
    <ThemeProvider>
      <LobbyTopbar onCreate={onCreate} />
    </ThemeProvider>
  );
}

describe("LobbyTopbar", () => {
  it("keeps creation one click away", async () => {
    // given
    const onCreate = vi.fn();
    render(topbar(onCreate));

    // when
    await user.click(screen.getByRole("button", { name: "New community" }));

    // then
    expect(onCreate).toHaveBeenCalled();
  });

  it("carries the brand, theme toggle and account menu", () => {
    // when
    render(topbar());

    // then
    expect(screen.getByRole("img", { name: "Axonia" })).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /switch to .* theme/i }),
    ).toBeInTheDocument();
    expect(screen.getByTestId("account-menu")).toBeInTheDocument();
  });
});

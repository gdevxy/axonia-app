import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Star } from "lucide-react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { EditionProvider } from "@/edition-context";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { openSlots } from "@/open-slots";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ user: { profile: { preferred_username: "alice" } } }),
}));

const edition = {
  ...openSlots,
  accountMenuItems: [
    {
      id: "elsewhere",
      label: "Elsewhere",
      href: "https://elsewhere.example/page",
      icon: Star,
    },
  ],
};

async function openMenu(menu = <AccountMenu />) {
  const user = userEvent.setup({ delay: null });
  render(
    <EditionProvider edition={edition}>
      <ThemeProvider>
        <QueryClientProvider client={new QueryClient()}>
          <MemoryRouter>{menu}</MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    </EditionProvider>,
  );
  await user.click(screen.getByRole("button", { name: "Account" }));
}

describe("the account menu's links to other sites", () => {
  it("open in a new tab, after the documentation and ahead of the theme", async () => {
    // when
    await openMenu();

    // then
    const link = screen.getByRole("menuitem", { name: "Elsewhere" });
    expect(link).toHaveAttribute("href", "https://elsewhere.example/page");
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", "noopener noreferrer");
    const names = screen
      .getAllByRole("menuitem")
      .map((item) => item.textContent);
    expect(names.slice(names.indexOf("Documentation"))).toEqual([
      "Documentation",
      "Elsewhere",
      "Dark theme",
      "Log out",
    ]);
  });
});

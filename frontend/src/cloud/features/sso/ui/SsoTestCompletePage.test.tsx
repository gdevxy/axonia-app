import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { SsoTestCompletePage } from "@/cloud/features/sso/ui/SsoTestCompletePage";
import { ThemeProvider } from "@/theme/ThemeProvider";

const renderPage = () =>
  render(
    <ThemeProvider>
      <SsoTestCompletePage />
    </ThemeProvider>,
  );

describe("SsoTestCompletePage", () => {
  it("says the test finished, for a reader holding no session", () => {
    renderPage();

    expect(
      screen.getByRole("heading", { name: "Sign-in test complete" }),
    ).toBeVisible();
    expect(screen.getByText(/This window can be closed/)).toBeVisible();
  });

  // The page is reached identically by a passing and a failing walk, and it can read neither: the
  // verdict went edge to origin, and this browser was signed out on the way here. Claiming an
  // outcome would be an assertion made from nothing.
  it("claims no outcome, because it has no way to know one", () => {
    const { container } = renderPage();

    const text = container.textContent ?? "";
    for (const claim of [
      /passed/i,
      /failed/i,
      /succe/i,
      /working/i,
      /verified/i,
    ]) {
      expect(text).not.toMatch(claim);
    }
  });
});

import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { MarketingActionsProvider } from "../marketing-actions";
import { MarketingTopBar } from "./MarketingTopBar";

vi.mock("@/components/patterns/ThemeToggle", () => ({
  ThemeToggle: () => <button type="button">theme</button>,
}));

const renderTopBar = (props: Readonly<{ showStart?: boolean }> = {}) =>
  render(
    <MarketingActionsProvider actions={{ startFree: vi.fn(), signIn: vi.fn() }}>
      <MarketingTopBar {...props} />
    </MarketingActionsProvider>,
  );

describe("MarketingTopBar", () => {
  it("always offers Sign in", () => {
    renderTopBar();
    expect(screen.getByRole("button", { name: /sign in/i })).toBeVisible();
  });

  it("hides the start button until asked to show it", () => {
    renderTopBar({ showStart: false });
    expect(screen.queryByRole("button", { name: /start a guild/i })).toBeNull();
  });

  it("shows the start button when showStart is true", () => {
    renderTopBar({ showStart: true });
    expect(
      screen.getByRole("button", { name: /start a guild/i }),
    ).toBeVisible();
  });

  it("leads to the ways to run a guild", () => {
    renderTopBar();
    expect(screen.getByRole("link", { name: "For companies" })).toHaveAttribute(
      "href",
      "#ways",
    );
  });

  it("takes the wordmark home", () => {
    renderTopBar();
    expect(screen.getByRole("link", { name: /axonia home/i })).toHaveAttribute(
      "href",
      "/",
    );
  });
});

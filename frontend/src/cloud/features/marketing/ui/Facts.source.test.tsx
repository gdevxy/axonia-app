import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

const source = { shown: false };

async function renderFacts() {
  vi.resetModules();
  vi.doMock("../marketing-links", async (original) => ({
    ...(await original<typeof import("../marketing-links")>()),
    SHOWS_SOURCE: source.shown,
  }));
  const { Facts } = await import("./Facts");
  render(<Facts />);
}

describe("the link to the source code", () => {
  beforeEach(() => {
    source.shown = false;
  });

  it("is nowhere while the code has not moved", async () => {
    await renderFacts();

    expect(screen.getByText(/inside a company network/)).toBeVisible();
    expect(screen.queryByRole("link")).not.toBeInTheDocument();
  });

  it("stands with the words on own servers once it is switched on", async () => {
    source.shown = true;
    await renderFacts();

    expect(
      screen.getByRole("link", { name: "The code is public" }),
    ).toHaveAttribute("href", "https://github.com/gdevxy/axonia-app");
  });
});

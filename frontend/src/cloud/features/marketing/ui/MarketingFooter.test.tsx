import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { MarketingFooter } from "./MarketingFooter";

describe("MarketingFooter", () => {
  it.each([
    ["Privacy", "/legal/privacy"],
    ["Terms", "/legal/terms"],
    ["Security", "/legal/security"],
  ])("links to %s", (name, href) => {
    render(<MarketingFooter />);

    expect(screen.getByRole("link", { name })).toHaveAttribute("href", href);
  });

  it("offers nothing beside the wordmark and the legal pages", () => {
    render(<MarketingFooter />);

    expect(screen.getAllByRole("link")).toHaveLength(4);
  });

  it("takes the wordmark home", () => {
    render(<MarketingFooter />);

    expect(screen.getByRole("link", { name: /axonia home/i })).toHaveAttribute(
      "href",
      "/",
    );
  });

  // The imprint renders a controller address that is still the literal FILL IN BEFORE PUBLISHING
  // placeholder. Offering it from the front door would hand a visitor exactly the opposite of what
  // this footer is for, so re-adding the link before the address is real must fail here first.
  it("does not offer the imprint, which is withheld until the controller address is real", () => {
    render(<MarketingFooter />);

    const hrefs = screen
      .getAllByRole("link")
      .map((link) => link.getAttribute("href"));

    expect(hrefs).not.toContain("/legal/imprint");
    expect(hrefs.filter((href) => href?.startsWith("/legal"))).toEqual([
      "/legal/privacy",
      "/legal/terms",
      "/legal/security",
    ]);
  });
});

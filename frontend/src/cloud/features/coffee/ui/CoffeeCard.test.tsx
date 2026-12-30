import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { CoffeeCard } from "./CoffeeCard";

describe("CoffeeCard", () => {
  it("offers a member the coffee page in a new tab, telling it nothing about where they came from", () => {
    // when
    render(<CoffeeCard isMember />);

    // then
    expect(
      screen.getByRole("complementary", { name: "Free, and made with coffee" }),
    ).toBeInTheDocument();
    const link = screen.getByRole("link", { name: "Buy me a coffee" });
    expect(link).toHaveAttribute("href", "https://buymeacoffee.com/gdevxy");
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", "noopener noreferrer");
  });

  it("is not shown to somebody who belongs to no community", () => {
    // when
    const { container } = render(<CoffeeCard isMember={false} />);

    // then
    expect(container).toBeEmptyDOMElement();
  });
});

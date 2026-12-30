import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { SectionTitle } from "@/components/ui/SectionTitle";

describe("SectionTitle", () => {
  it("is a second level heading its section can be named by", () => {
    // when
    render(<SectionTitle id="keys">Keys</SectionTitle>);

    // then
    expect(
      screen.getByRole("heading", { level: 2, name: "Keys" }),
    ).toHaveAttribute("id", "keys");
  });

  it("marks a part with irreversible acts", () => {
    // when
    render(<SectionTitle tone="danger">Danger zone</SectionTitle>);

    // then
    expect(screen.getByRole("heading")).toHaveClass("text-danger-ink");
  });
});

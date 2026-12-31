import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { ScrollFade } from "@/components/patterns/ScrollFade";

describe("ScrollFade", () => {
  it("is plain content while everything fits", () => {
    render(<ScrollFade label="Programme">Talks</ScrollFade>);
    expect(screen.getByText("Talks")).toBeInTheDocument();
    expect(screen.queryByRole("region")).not.toBeInTheDocument();
  });

  it("is a named place the keyboard reaches once it scrolls", () => {
    // given
    const height = vi
      .spyOn(Element.prototype, "scrollHeight", "get")
      .mockReturnValue(300);

    // when
    render(<ScrollFade label="Programme">Talks</ScrollFade>);

    // then
    expect(screen.getByRole("region", { name: "Programme" })).toHaveAttribute(
      "tabindex",
      "0",
    );
    height.mockRestore();
  });
});

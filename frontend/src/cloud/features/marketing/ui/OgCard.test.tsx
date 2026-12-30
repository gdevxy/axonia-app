import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { OgCard } from "./OgCard";

describe("OgCard", () => {
  it("names the product", () => {
    render(<OgCard />);
    expect(screen.getByText("axonia")).toBeVisible();
  });

  it("carries the headline of the front door", () => {
    render(<OgCard />);
    expect(screen.getByText("What a guild learns stays alive")).toBeVisible();
  });

  it("carries the positioning line a reader sees in a social preview", () => {
    render(<OgCard />);
    expect(
      screen.getByText(/software engineering community of practice/i),
    ).toBeVisible();
  });
});

import { render, screen } from "@testing-library/react";
import { expect, it } from "vitest";

import { DateTile } from "@/features/events/ui/DateTile";

it("names the year of a day that is not in this one", () => {
  // when
  render(<DateTile iso="2019-11-20T12:00:00Z" />);

  // then
  expect(screen.getByText("20")).toBeInTheDocument();
  expect(screen.getByText("Nov 2019")).toBeInTheDocument();
});

it("leaves the current year out", () => {
  // when
  const { container } = render(<DateTile iso={new Date().toISOString()} />);

  // then
  expect(container).not.toHaveTextContent(String(new Date().getFullYear()));
});

import { render, screen } from "@testing-library/react";
import { expect, it } from "vitest";

import { Facts } from "./Facts";

it("links the words on own servers to the public source code", () => {
  render(<Facts />);

  expect(screen.getByText(/inside a company network/)).toContainElement(
    screen.getByRole("link", { name: "The code is public" }),
  );
  expect(
    screen.getByRole("link", { name: "The code is public" }),
  ).toHaveAttribute("href", "https://github.com/gdevxy/axonia-app");
});

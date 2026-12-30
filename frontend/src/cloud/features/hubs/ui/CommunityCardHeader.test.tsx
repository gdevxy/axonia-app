import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { CommunityCardHeader } from "./CommunityCardHeader";

function renderHeader(memberCount: number) {
  render(
    <CommunityCardHeader
      name="Rust Practitioners"
      tagline={null}
      memberCount={memberCount}
    />,
  );
}

describe("CommunityCardHeader", () => {
  it("counts a single member in the singular", () => {
    // when
    renderHeader(1);

    // then
    expect(screen.getByText("1 member")).toBeInTheDocument();
  });

  it("counts several members in the plural", () => {
    // when
    renderHeader(3);

    // then
    expect(screen.getByText("3 members")).toBeInTheDocument();
  });
});

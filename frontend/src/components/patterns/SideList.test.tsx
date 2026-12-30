import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";

import type { NavGroup } from "@/components/patterns/nav-types";
import { SideList } from "@/components/patterns/SideList";

const GROUPS: NavGroup[] = [
  {
    label: "Organization",
    chrome: "none",
    items: [{ to: "/s/general", label: "General", icon: null, end: true }],
  },
  {
    label: "People & access",
    items: [{ to: "/s/roles", label: "Roles", icon: null }],
  },
  {
    label: "Data",
    chrome: "divider",
    items: [{ to: "/s/data-export", label: "Data export", icon: null }],
  },
];

describe("SideList", () => {
  it("names every group for a screen reader and draws only the names that help", () => {
    // when
    render(
      <MemoryRouter initialEntries={["/s/roles/4"]}>
        <SideList groups={GROUPS} testId="side" />
      </MemoryRouter>,
    );

    // then
    const side = within(screen.getByTestId("side"));
    expect(
      side
        .getAllByRole("navigation")
        .map((group) => group.getAttribute("aria-label")),
    ).toEqual(["Organization", "People & access", "Data"]);
    expect(side.getByText("People & access")).toBeInTheDocument();
    expect(side.queryByText("Organization")).not.toBeInTheDocument();
    expect(side.queryByText("Data")).not.toBeInTheDocument();
  });

  it("keeps a section lit on the pages below it", () => {
    // when
    render(
      <MemoryRouter initialEntries={["/s/roles/4"]}>
        <SideList groups={GROUPS} testId="side" />
      </MemoryRouter>,
    );

    // then
    expect(screen.getByRole("link", { current: "page" })).toHaveTextContent(
      "Roles",
    );
  });
});

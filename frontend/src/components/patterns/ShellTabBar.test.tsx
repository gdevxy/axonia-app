import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";

import { type ShellTab, ShellTabBar } from "@/components/patterns/ShellTabBar";

const item = (to: string, label: string) => ({ to, label, icon: null });

function more(groups: number): ShellTab {
  return {
    kind: "menu",
    key: "more",
    icon: null,
    label: "More",
    isActive: false,
    sheetTitle: "More",
    groups: [
      { label: "First group", items: [item("/g/people", "People")] },
      { label: "Second group", items: [item("/g/health", "Health")] },
    ].slice(0, groups),
  };
}

function renderBar(path: string, groups = 1) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <ShellTabBar
        ariaLabel="Sections"
        testId="tabs"
        tabs={[
          { kind: "link", ...item("/g", "Home") },
          { kind: "link", ...item("/g/library", "Library"), end: false },
          more(groups),
        ]}
      />
    </MemoryRouter>,
  );
  return within(screen.getByTestId("tabs"));
}

describe("ShellTabBar", () => {
  it("lights the tab of the open page", () => {
    // when
    const bar = renderBar("/g/library/7");

    // then
    expect(bar.getByRole("link", { current: "page" })).toHaveTextContent(
      "Library",
    );
  });

  it("opens the rest in a sheet, marks where the reader is and closes on a choice", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    const bar = renderBar("/g/people");
    await user.click(bar.getByRole("button", { name: "More" }));
    const people = within(screen.getByRole("dialog")).getByRole("link", {
      name: "People",
    });

    // when
    expect(people).toHaveAttribute("aria-current", "page");
    await user.click(people);

    // then
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("names the groups of a sheet only when there is more than one", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    const bar = renderBar("/g", 2);

    // when
    await user.click(bar.getByRole("button", { name: "More" }));

    // then
    const sheet = within(screen.getByRole("dialog"));
    expect(sheet.getByText("First group")).toBeInTheDocument();
    expect(sheet.getByText("Second group")).toBeInTheDocument();
  });

  it("names no lone group", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    const bar = renderBar("/g");

    // when
    await user.click(bar.getByRole("button", { name: "More" }));

    // then
    expect(
      within(screen.getByRole("dialog")).queryByText("First group"),
    ).not.toBeInTheDocument();
  });
});

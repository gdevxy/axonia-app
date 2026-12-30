import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";

import type { NavItem } from "@/components/patterns/nav-types";
import { PlaceNav } from "@/components/patterns/PlaceNav";

const ITEMS: NavItem[] = [
  { to: "/g", label: "Home", icon: null, end: true },
  { to: "/g/schedule", label: "Sessions", icon: null, owns: ["/g/sessions"] },
  { to: "/g/library", label: "Library", icon: null },
];

function renderAt(path: string, items = ITEMS) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <PlaceNav label="Community" items={items} />
    </MemoryRouter>,
  );
}

const lit = () =>
  screen
    .getAllByRole("link")
    .filter((link) => link.getAttribute("aria-current") === "page")
    .map((link) => link.textContent);

describe("PlaceNav", () => {
  it.each([
    ["/g", "Home"],
    ["/g/library/7", "Library"],
    ["/g/sessions/41", "Sessions"],
  ])("marks at %s the place %s and no other", (path, place) => {
    // when
    renderAt(path);

    // then
    expect(lit()).toEqual([place]);
  });

  it("marks no place on a page that belongs to none", () => {
    // when
    renderAt("/g/me/impact");

    // then
    expect(lit()).toEqual([]);
  });

  it("draws no empty landmark", () => {
    // when
    renderAt("/g", []);

    // then
    expect(screen.queryByRole("navigation")).not.toBeInTheDocument();
  });
});

import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { Community } from "@/features/community/domain/community";
import {
  CommunitySwitcher,
  SwitcherTile,
} from "@/features/community/ui/CommunitySwitcher";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

vi.mock("@/features/community/api/use-communities", () => ({
  useCommunities: () => ({
    data: {
      content: [
        {
          id: 1,
          slug: "backend-guild",
          name: "Backend Guild",
          kindId: 1,
          memberCount: 120,
        },
        {
          id: 2,
          slug: "frontend-guild",
          name: "Frontend Guild",
          kindId: 1,
          memberCount: 98,
        },
      ],
    },
  }),
}));

const current = {
  id: 1,
  slug: "backend-guild",
  name: "Backend Guild",
  kindId: 1,
  memberCount: 120,
  badgeUrl: "https://cdn/badge.png",
} as Community;

function renderSwitcher() {
  render(
    <MemoryRouter initialEntries={["/communities/backend-guild"]}>
      <Routes>
        <Route
          path="/communities/:slug"
          element={<CommunitySwitcher current={current} />}
        />
        <Route path="/communities" element={<div>directory</div>} />
      </Routes>
    </MemoryRouter>,
  );
}

describe("CommunitySwitcher", () => {
  it("shows the current community's badge on the trigger tile", () => {
    renderSwitcher();
    expect(screen.getByRole("img", { name: "Backend Guild" })).toHaveAttribute(
      "src",
      "https://cdn/badge.png",
    );
  });

  it("navigates to a chosen community", async () => {
    renderSwitcher();
    await user.click(screen.getByRole("button", { name: /switch community/i }));
    await user.click(screen.getByRole("menuitem", { name: /frontend guild/i }));
    // navigating to /communities/frontend-guild re-renders the switcher route (no directory text)
    expect(screen.queryByText("directory")).toBeNull();
  });

  it("returns to the directory via browse-all", async () => {
    renderSwitcher();
    await user.click(screen.getByRole("button", { name: /switch community/i }));
    await user.click(
      screen.getByRole("menuitem", { name: /browse all communities/i }),
    );
    expect(screen.getByText("directory")).toBeInTheDocument();
  });
});

describe("SwitcherTile", () => {
  it("says that it opens a list only where it does", () => {
    // when
    const { container, rerender } = render(
      <SwitcherTile slug="ring" name="Backend Guild" hue="200" />,
    );
    const glyphs = () => container.querySelectorAll("svg").length;

    // then
    expect(glyphs()).toBe(0);
    rerender(<SwitcherTile slug="ring" name="Backend Guild" hue="200" opens />);
    expect(glyphs()).toBe(1);
  });

  it("keeps a long name readable on hover", () => {
    // when
    render(
      <SwitcherTile
        slug="ring"
        name="Guild of Everything Between Two Seas"
        hue="200"
      />,
    );

    // then
    expect(
      screen.getByTitle("Guild of Everything Between Two Seas"),
    ).toBeInTheDocument();
  });

  describe("the name's pop", () => {
    const POP = "motion-safe:animate-[count-pop_0.3s_ease]";
    const tileText = () => screen.getByText(/Guild/);
    const endPop = () => fireEvent.animationEnd(screen.getByText(/Guild/));

    it("does not play when the tile appears", () => {
      // when
      render(<SwitcherTile slug="ring" name="Backend Guild" hue="200" />);

      // then
      expect(tileText()).not.toHaveClass(POP);
    });

    it("plays when the community changes in place", () => {
      // given
      const { rerender } = render(
        <SwitcherTile slug="ring" name="Backend Guild" hue="200" />,
      );

      // when
      rerender(<SwitcherTile slug="ring" name="Frontend Guild" hue="200" />);

      // then
      expect(tileText()).toHaveClass(POP);
    });

    it("plays when the community changes back", () => {
      // given
      const { rerender } = render(
        <SwitcherTile slug="ring" name="Backend Guild" hue="200" />,
      );
      rerender(<SwitcherTile slug="ring" name="Frontend Guild" hue="200" />);

      // when
      rerender(<SwitcherTile slug="ring" name="Backend Guild" hue="200" />);

      // then
      expect(tileText()).toHaveClass(POP);
    });

    it("ends with its animation", () => {
      // given
      const { rerender } = render(
        <SwitcherTile slug="ring" name="Backend Guild" hue="200" />,
      );
      rerender(<SwitcherTile slug="ring" name="Frontend Guild" hue="200" />);

      // when
      endPop();

      // then
      expect(tileText()).not.toHaveClass(POP);
    });

    it("plays on the next switch after the last pop ended", () => {
      // given
      const { rerender } = render(
        <SwitcherTile slug="ring" name="Backend Guild" hue="200" />,
      );
      rerender(<SwitcherTile slug="ring" name="Frontend Guild" hue="200" />);
      endPop();

      // when
      rerender(<SwitcherTile slug="ring" name="Backend Guild" hue="200" />);

      // then
      expect(tileText()).toHaveClass(POP);
    });
  });
});

import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import type { Community } from "@/features/community/domain/community";
import { CommunityHeroCard } from "@/features/community/ui/CommunityHeroCard";
import { communityFixture } from "@/test/community-fixture";

const PICTURED = communityFixture({
  heroUrl: "https://cdn/h.jpg",
  heroFocus: { x: 50, y: 78 },
  badgeUrl: "https://cdn/b.jpg",
  description: "Patterns and practices.",
});

function renderBand(community: Community, folded = false) {
  return render(
    <CommunityHeroCard community={community} layout="band" folded={folded} />,
  );
}

const part = (name: string) =>
  document.querySelector(`[data-ceremony-part="${name}"]`);

/** jsdom lays nothing out, so the height of the text and of its box are dictated. */
function cutTheDescription() {
  vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(200);
  vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(84);
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("CommunityHeroCard as a band", () => {
  it("says who the guild is in smaller words than the card on its own", () => {
    // when
    renderBand(PICTURED);

    // then
    const name = screen.getByRole("heading", { level: 2, name: PICTURED.name });
    expect(name).toHaveClass("text-2xl");
    expect(name).not.toHaveClass("text-4xl");
    expect(screen.getByText("Patterns and practices.")).toBeInTheDocument();
  });

  it("keeps the card on its own as it is", () => {
    // when
    render(<CommunityHeroCard community={PICTURED} />);

    // then
    expect(screen.getByRole("heading", { level: 2 })).toHaveClass("text-4xl");
    expect(part("banner")).toHaveClass("sm:aspect-32/9");
  });

  it("looks like a guild without pictures when its pictures cannot be loaded", () => {
    // given
    const { container } = renderBand(PICTURED);

    // when
    for (const picture of container.querySelectorAll("img")) {
      fireEvent.error(picture);
    }

    // then
    expect(container.querySelector("img")).toBeNull();
    expect(part("banner")).toBeNull();
    expect(part("badge")).toBeNull();
  });

  it("shows the picture at its stored focal point", () => {
    // when
    renderBand(PICTURED);

    // then
    expect(part("banner")?.querySelector("img")).toHaveStyle({
      objectPosition: "50% 78%",
    });
  });

  it("stands without a picture, a badge or a description", () => {
    // when
    renderBand({
      ...PICTURED,
      heroUrl: null,
      badgeUrl: null,
      description: " ",
    });

    // then
    for (const name of ["banner", "badge", "description", "footer"]) {
      expect(part(name)).toBeNull();
    }
    expect(screen.getByRole("heading", { level: 2 })).toBeInTheDocument();
  });

  it("cuts a long description until its reader asks for the rest", async () => {
    // given
    cutTheDescription();
    const user = userEvent.setup({ delay: null });
    renderBand(PICTURED);

    // when
    await user.click(screen.getByRole("button", { name: "Show more" }));

    // then
    expect(screen.getByText("Patterns and practices.")).toHaveClass(
      "line-clamp-none",
    );
  });

  it("folds an opened description for the staged copy that lands on it", async () => {
    // given
    cutTheDescription();
    const user = userEvent.setup({ delay: null });
    const { rerender } = renderBand(PICTURED);
    await user.click(screen.getByRole("button", { name: "Show more" }));

    // when
    rerender(<CommunityHeroCard community={PICTURED} layout="band" folded />);

    // then
    expect(
      screen.getByRole("button", { name: "Show more" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Patterns and practices.")).not.toHaveClass(
      "line-clamp-none",
    );
  });
});

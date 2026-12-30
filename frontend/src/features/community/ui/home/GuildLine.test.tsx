import { fireEvent, render, screen } from "@testing-library/react";
import { expect, it } from "vitest";

import { GuildLine } from "@/features/community/ui/home/GuildLine";
import { communityFixture } from "@/test/community-fixture";

it("drops a badge whose picture cannot be loaded", () => {
  // given
  const { container } = render(
    <GuildLine
      community={communityFixture({ name: "Guild", badgeUrl: "/gone.png" })}
    />,
  );
  const badge = container.querySelector("img");
  expect(badge).toHaveAttribute("src", "/gone.png");

  // when
  fireEvent.error(badge!);

  // then
  expect(container.querySelector("img")).toBeNull();
  expect(screen.getByText("Guild")).toBeInTheDocument();
});

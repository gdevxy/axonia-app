import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { SessionNeighbours } from "@/features/events/ui/SessionNeighbours";
import { stubFetchRoutes } from "@/test/fetch-routes";
import {
  homeRoutes,
  MIDNIGHT_IN_ZURICH,
  NEXT,
  PAST,
} from "@/test/guild-home-view";
import { renderInGuild } from "@/test/guild-session-view";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("SessionNeighbours", () => {
  it("leads from the last session back to the one before it", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderInGuild(<SessionNeighbours slug="guild" sessionId={NEXT.id} />);

    // then
    expect(
      await screen.findByRole("link", { name: "Before: January 10" }),
    ).toHaveAttribute("href", `/communities/guild/sessions/${PAST.id}`);
    expect(screen.getAllByRole("link")).toHaveLength(1);
  });

  it("dates a neighbour on the clock of its series", async () => {
    // given
    stubFetchRoutes(homeRoutes([MIDNIGHT_IN_ZURICH, NEXT]));

    // when
    renderInGuild(<SessionNeighbours slug="guild" sessionId={NEXT.id} />);

    // then
    expect(
      await screen.findByRole("link", { name: "Before: November 4" }),
    ).toBeInTheDocument();
  });

  it("leads from the first session on to the one after it", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderInGuild(<SessionNeighbours slug="guild" sessionId={PAST.id} />);

    // then
    expect(
      await screen.findByRole("link", { name: "After: March 10" }),
    ).toHaveAttribute("href", `/communities/guild/sessions/${NEXT.id}`);
    expect(screen.getAllByRole("link")).toHaveLength(1);
  });
});

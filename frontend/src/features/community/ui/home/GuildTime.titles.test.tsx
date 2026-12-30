import { screen, within } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import { stubFetchRoutes } from "@/test/fetch-routes";
import {
  homeRoutes,
  MIDNIGHT_IN_ZURICH,
  NEXT,
  PAST,
  renderGuildTime,
} from "@/test/guild-home-view";
import { aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/community/api/use-organizer", () => ({
  useIsOrganizer: () => false,
}));

afterEach(() => {
  vi.restoreAllMocks();
});

const talks = async () =>
  within(await screen.findByRole("list", { name: "Talks" }));

const upcoming = (slots: ReturnType<typeof aSlot>[]) => ({
  ...NEXT,
  displayTitle: "Fast lists",
  sections: [aSection({ id: 5, slots })],
});

it("says a title once when the session is named after its only talk", async () => {
  // given
  const only = upcoming([aSlot({ id: 21, title: "Fast lists" })]);
  stubFetchRoutes(homeRoutes([PAST, only]));

  // when
  renderGuildTime();

  // then
  expect(await (await talks()).findByText("Bob Stone")).toBeInTheDocument();
  expect(screen.getAllByText("Fast lists")).toHaveLength(1);
});

it("keeps every title when the session holds several talks", async () => {
  // given
  const several = upcoming([
    aSlot({ id: 21, title: "Fast lists" }),
    aSlot({ id: 23, title: "Slow lists" }),
  ]);
  stubFetchRoutes(homeRoutes([PAST, several]));

  // when
  renderGuildTime();

  // then
  const list = await talks();
  expect(list.getByText("Fast lists")).toBeInTheDocument();
  expect(list.getByText("Slow lists")).toBeInTheDocument();
});

it("claims no free place in a session without a part to put a talk in", async () => {
  // given
  const bare = { ...NEXT, sections: [] };
  stubFetchRoutes(homeRoutes([PAST, bare]));

  // when
  renderGuildTime();

  // then
  expect(
    await screen.findByText("No talk is planned yet."),
  ).toBeInTheDocument();
  expect(screen.queryByText(/still free/)).not.toBeInTheDocument();
});

it("dates the line on the clock of the series", async () => {
  // given
  stubFetchRoutes(homeRoutes([PAST, MIDNIGHT_IN_ZURICH]));

  // when
  renderGuildTime();

  // then
  expect(
    await screen.findByRole("slider", { name: "Session" }),
  ).toHaveAttribute("aria-valuetext", expect.stringMatching(/^Nov 4, 2026, /));
});

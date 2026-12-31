import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useIsOrganizer } from "@/features/community/api/use-organizer";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { homeRoutes, renderGuildTime } from "@/test/guild-home-view";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/community/api/use-organizer");

const user = userEvent.setup({ delay: null });

const monthly = (count: number) =>
  Array.from({ length: count }, (_, place) =>
    aScheduledSession({
      id: place + 1,
      status: "HELD",
      title: `Session ${place + 1}`,
      displayTitle: `Session ${place + 1}`,
      scheduledAt: new Date(Date.UTC(2022, place, 12, 10)).toISOString(),
    }),
  );

/** A session still being read shows its name too, on a heading the loaded one replaces. */
const standsAt = (name: string) =>
  waitFor(() => {
    expect(screen.getByRole("heading", { level: 1, name })).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Open the session" }),
    ).toBeInTheDocument();
  });
const line = () => screen.getByRole("slider", { name: "Session" });
const arrow = (name: string) => screen.getByRole("button", { name });

beforeEach(() => {
  vi.mocked(useIsOrganizer).mockReturnValue(false);
});

afterEach(() => {
  vi.restoreAllMocks();
  window.history.replaceState(null, "", "/");
});

describe("a guild with years behind it", () => {
  it("opens on its last year and leads into the time before", async () => {
    // given
    stubFetchRoutes(homeRoutes(monthly(40)));
    renderGuildTime();
    await standsAt("Session 40");
    expect(line()).toHaveAttribute("min", "27");
    expect(line()).toHaveAttribute("max", "39");
    expect(arrow("Later sessions")).toBeDisabled();

    // when
    await user.click(arrow("Earlier sessions"));

    // then
    await standsAt("Session 27");
    expect(line()).toHaveAttribute("min", "20");
    expect(line()).toHaveAttribute("max", "31");

    // when
    await user.click(arrow("Later sessions"));

    // then
    await standsAt("Session 33");
  });

  it("stands still while the reader moves inside the year", async () => {
    // given
    stubFetchRoutes(homeRoutes(monthly(40)));
    renderGuildTime();
    await standsAt("Session 40");

    // when
    await user.keyboard("{ArrowLeft}{ArrowLeft}{ArrowLeft}");

    // then
    await standsAt("Session 37");
    expect(line()).toHaveAttribute("min", "27");
  });

  it("goes past the end of the year with the arrow keys of the line itself", async () => {
    // given
    stubFetchRoutes(homeRoutes(monthly(40)));
    renderGuildTime("/communities/guild?session=1");
    await standsAt("Session 1");
    expect(arrow("Earlier sessions")).toBeDisabled();
    expect(line()).toHaveAttribute("max", "12");
    line().focus();

    // when
    await user.keyboard("{ArrowRight>13/}");

    // then
    await standsAt("Session 14");
    expect(line()).toHaveAttribute("min", "8");
    expect(line()).toHaveFocus();
  });

  it("shows no arrows while everything fits in one year", async () => {
    // given
    stubFetchRoutes(homeRoutes(monthly(10)));

    // when
    renderGuildTime();

    // then
    await standsAt("Session 10");
    expect(
      screen.queryByRole("button", { name: "Earlier sessions" }),
    ).not.toBeInTheDocument();
  });
});

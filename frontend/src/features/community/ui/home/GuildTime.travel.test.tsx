import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useIsOrganizer } from "@/features/community/api/use-organizer";
import { stubFetchRoutes } from "@/test/fetch-routes";
import {
  homeRoutes,
  NEXT,
  PAST,
  renderGuildTime,
} from "@/test/guild-home-view";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/community/api/use-organizer");

const user = userEvent.setup({ delay: null });

const heading = (name: string) =>
  screen.findByRole("heading", { level: 1, name });

beforeEach(() => {
  vi.mocked(useIsOrganizer).mockReturnValue(false);
});

afterEach(() => {
  vi.restoreAllMocks();
  window.history.replaceState(null, "", "/");
});

describe("travelling through a guild's sessions", () => {
  it("goes back with the arrow keys and offers the way to the present", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    await heading("Fast lists");

    // when
    await user.keyboard("{ArrowLeft}");

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Watch the recording" }),
    ).toHaveAttribute("href", "https://meet.example/rec");
    await user.click(
      screen.getByRole("button", { name: "Back to the present" }),
    );
    expect(await heading("Fast lists")).toBeInTheDocument();
  });

  it("stops at either end of the line", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    await heading("Fast lists");

    // when
    await user.keyboard("{ArrowRight}{ArrowLeft}{ArrowLeft}{ArrowLeft}");

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
  });

  it("leaves the arrow keys to a field somebody types in", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    await heading("Fast lists");
    const field = document.createElement("input");
    document.body.append(field);

    // when
    field.focus();
    await user.keyboard("{ArrowLeft}");

    // then
    expect(await heading("Fast lists")).toBeInTheDocument();
    field.remove();
  });

  it("moves along the line to the session it is dragged to", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    const line = await screen.findByRole("slider", { name: "Session" });

    // when
    fireEvent.change(line, { target: { value: "0" } });

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
    expect(line).toHaveAttribute(
      "aria-valuetext",
      expect.stringContaining("Jan 10, 2026"),
    );
  });

  it("moves one session for a sideways wheel and none for a scroll", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    await heading("Fast lists");
    const stage = screen.getByRole("region", { name: "Sessions through time" });

    // when
    fireEvent.wheel(stage, { deltaX: 5, deltaY: -200 });
    expect(await heading("Fast lists")).toBeInTheDocument();
    fireEvent.wheel(stage, { deltaX: -30, deltaY: 0 });
    fireEvent.wheel(stage, { deltaX: -40, deltaY: 0 });

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
  });

  it("moves one session for a swipe", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();
    await heading("Fast lists");
    const stage = screen.getByRole("region", { name: "Sessions through time" });

    // when
    fireEvent.touchStart(stage, { touches: [{ clientX: 100, clientY: 10 }] });
    fireEvent.touchEnd(stage, {
      changedTouches: [{ clientX: 220, clientY: 14 }],
    });

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
  });

  it("opens where the address says and keeps the address in step", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderGuildTime("/communities/guild?session=1");

    // then
    expect(await heading("Hooks")).toBeInTheDocument();
    await waitFor(() => expect(window.location.search).toBe("?session=1"));
    await user.click(
      screen.getByRole("button", { name: "Back to the present" }),
    );
    await waitFor(() => expect(window.location.search).toBe(""));
  });

  it("asks an organizer whether a past session took place", async () => {
    // given
    const unanswered = aScheduledSession({
      ...PAST,
      status: "SCHEDULED",
      recordingUrl: null,
    });
    const routes = homeRoutes([unanswered, NEXT]);
    stubFetchRoutes(routes);
    vi.mocked(useIsOrganizer).mockReturnValue(true);

    // when
    renderGuildTime("/communities/guild?session=1");

    // then
    expect(
      await screen.findByText("Did this session happen?"),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "It happened" })).toBeEnabled();
  });

  it("tells a session it could not read apart, and reads it again on request", async () => {
    // given
    let up = false;
    stubFetchRoutes({
      ...homeRoutes(),
      "/axonia/sessions/2": () =>
        up ? NEXT : new Response("{}", { status: 500 }),
    });
    renderGuildTime();

    // when
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load this session.",
    );
    up = true;
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // then
    expect(await heading("Fast lists")).toBeInTheDocument();
  });
});

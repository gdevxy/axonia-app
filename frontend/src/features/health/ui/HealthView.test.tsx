import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useOpenWork } from "@/features/health/api/use-open-work";
import type { OpenWork } from "@/features/health/domain/help";
import {
  snapshotFixture,
  troubledSnapshotFixture,
} from "@/features/health/domain/snapshot-fixture";
import { ApiError } from "@/lib/api-client";
import {
  mockFailure,
  mockLoaded,
  mockLoading,
  renderHealthView,
} from "@/test/health-view";

vi.mock("@/features/health/api/use-help-rights", () => ({
  useHelpRights: vi.fn(),
}));
vi.mock("@/features/health/api/use-health", () => ({
  useHealthSnapshot: vi.fn(),
}));
vi.mock("@/features/health/api/use-open-work", () => ({
  useOpenWork: vi.fn(),
}));

beforeEach(() => vi.clearAllMocks());

describe("HealthView", () => {
  it("asks three questions", () => {
    // given
    mockLoaded(snapshotFixture());

    // when
    renderHealthView();

    // then
    for (const name of [
      "Who carries it?",
      "Is it alive?",
      "Is it paying off?",
    ]) {
      expect(screen.getByRole("heading", { name })).toBeInTheDocument();
    }
  });

  it("opens on the summary of the three statuses", () => {
    // given
    mockLoaded(snapshotFixture());

    // when
    renderHealthView();

    // then
    expect(
      screen.getByText(
        (_, element) =>
          element?.tagName === "H1" &&
          element.textContent ===
            "Meeting about monthly, with 9 different speakers from 7 teams. Library knowledge is being opened but has not paid off yet.",
      ),
    ).toBeVisible();
    expect(screen.getByText("about monthly").tagName).toBe("STRONG");
  });

  it("shows the readings of the window above its figure", () => {
    // given
    mockLoaded(snapshotFixture());

    // when
    renderHealthView();

    // then
    expect(
      screen.getByRole("article", { name: "Past sessions" }),
    ).toBeVisible();
    expect(
      screen.getByRole("group", { name: /^Last 90 days: / }),
    ).toBeVisible();
  });

  it("never says bus factor or participation", () => {
    // given
    mockLoaded(snapshotFixture());

    // when
    renderHealthView();

    // then
    expect(screen.queryByText(/bus factor/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/participation/i)).not.toBeInTheDocument();
  });

  it("dates its own header from the snapshot it is showing", () => {
    // given
    mockLoaded(snapshotFixture({ window: "180d" }));

    // when
    renderHealthView();

    // then
    expect(
      screen.getByText("Last 180 days, compared with the 180 days before"),
    ).toBeInTheDocument();
  });

  it("offers a dormant community its one next move", () => {
    // given
    const dormant = troubledSnapshotFixture();
    dormant.cadence = {
      ...dormant.cadence,
      rhythm: "DORMANT",
      sessionsHeld: 0,
      status: { code: "DORMANT", level: "WORRY" },
    };
    mockLoaded(dormant);

    // when
    renderHealthView();

    // then
    expect(
      screen.getByRole("link", { name: "Schedule a session" }),
    ).toBeInTheDocument();
  });

  it("keeps the next move from a viewer who is not a member, who cannot schedule", () => {
    // given - an organization role reading health without joining
    const dormant = troubledSnapshotFixture();
    dormant.cadence = {
      ...dormant.cadence,
      rhythm: "DORMANT",
      sessionsHeld: 0,
      status: { code: "DORMANT", level: "WORRY" },
    };
    mockLoaded(dormant);

    // when
    renderHealthView({ member: false });

    // then
    expect(screen.getByText("This community is quiet")).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "Schedule a session" }),
    ).not.toBeInTheDocument();
  });

  it("holds the next move back until membership is resolved", () => {
    // given
    const dormant = troubledSnapshotFixture();
    dormant.cadence = {
      ...dormant.cadence,
      rhythm: "DORMANT",
      sessionsHeld: 0,
      status: { code: "DORMANT", level: "WORRY" },
    };
    mockLoaded(dormant);

    // when
    renderHealthView({ isLoading: true });

    // then
    expect(
      screen.queryByRole("link", { name: "Schedule a session" }),
    ).not.toBeInTheDocument();
  });

  it("keeps the next move away from a community that is alive", () => {
    // given
    mockLoaded(troubledSnapshotFixture());

    // when
    renderHealthView();

    // then
    expect(
      screen.queryByRole("link", { name: "Schedule a session" }),
    ).not.toBeInTheDocument();
  });

  it("explains the organizer gate on a 403", () => {
    // given
    mockFailure(new ApiError(403, "forbidden"));

    // when
    renderHealthView();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Community health is not open to this account.",
    );
  });

  it("falls back to a generic failure with a way to try again", () => {
    // given
    mockFailure(new ApiError(500, "boom"));

    // when
    renderHealthView();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the health snapshot.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeVisible();
  });

  it("shows a loading state", () => {
    // given
    mockLoading();

    // when
    renderHealthView();

    // then
    expect(screen.getByText(/loading/i)).toBeInTheDocument();
  });

  describe("the one thing that helps each question", () => {
    const work: OpenWork = {
      upcoming: { id: 7, at: "2026-12-04T17:00:00Z", freePlaces: 2 },
      unclosed: [{ id: 5, at: "2026-10-28T17:00:00Z" }],
      withoutResources: [{ id: 4, at: "2026-09-26T17:00:00Z" }],
    };

    beforeEach(() => vi.mocked(useOpenWork).mockReturnValue(work));

    it("links to where it is done", () => {
      // given
      mockLoaded(snapshotFixture());

      // when
      renderHealthView();

      // then
      const target = (name: string) =>
        screen.getByRole("link", { name }).getAttribute("href");
      expect(target("Fill a free place")).toBe("/communities/ring/sessions/7");
      expect(target("Close 28 Oct")).toBe("/communities/ring/sessions/5");
      expect(target("Add to 26 Sep")).toBe("/communities/ring/sessions/4");
    });

    it("stays away from a viewer who is not a member", () => {
      // given
      mockLoaded(snapshotFixture());

      // when
      renderHealthView({ member: false });

      // then
      expect(screen.queryByRole("link")).not.toBeInTheDocument();
    });

    it("gives way to the single next move of a dormant community", () => {
      // given
      const dormant = troubledSnapshotFixture();
      dormant.cadence = { ...dormant.cadence, rhythm: "DORMANT" };
      mockLoaded(dormant);

      // when
      renderHealthView();

      // then
      expect(screen.getAllByRole("link")).toHaveLength(1);
    });
  });
});

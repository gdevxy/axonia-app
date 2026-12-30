import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  snapshotFixture,
  troubledSnapshotFixture,
} from "@/features/health/domain/snapshot-fixture";
import { AliveQuestion } from "@/features/health/ui/questions/AliveQuestion";
import { factText as fact } from "@/test/health-view";

function withCadence(
  cadence: Partial<HealthSnapshot["cadence"]>,
  snapshot = snapshotFixture(),
): HealthSnapshot {
  return { ...snapshot, cadence: { ...snapshot.cadence, ...cadence } };
}

describe("AliveQuestion", () => {
  it("is headed by its question and judged by the alive pill", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(screen.getByRole("heading", { name: "Is it alive?" })).toBeVisible();
    expect(screen.getByText("On rhythm")).toHaveAttribute("data-level", "GOOD");
  });

  it("states the typical gap between sessions", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(fact("typical gap between sessions, about monthly")).toBe(
      "32 days typical gap between sessions, about monthly",
    );
    expect(screen.queryByText(/median/i)).not.toBeInTheDocument();
  });

  it("states a gap under a day as such rather than as zero days", () => {
    // when
    render(<AliveQuestion snapshot={withCadence({ medianGapDays: 0 })} />);

    // then
    expect(fact(/^typical gap between sessions/)).toMatch(
      /^Under a day typical gap between sessions/,
    );
  });

  it("states the next session's date", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(screen.getByText("Next session on 4 Dec.")).toBeVisible();
  });

  it("dates the next session in the reader's zone, so a 19:00 New York session on 4 Dec reads 4 Dec", () => {
    // when
    render(
      <AliveQuestion
        snapshot={withCadence({ nextSessionAt: "2026-12-05T00:00:00Z" })}
      />,
    );

    // then
    expect(screen.getByText("Next session on 4 Dec.")).toBeVisible();
  });

  it("states none scheduled when nothing is ahead", () => {
    // when
    render(<AliveQuestion snapshot={withCadence({ nextSessionAt: null })} />);

    // then
    expect(screen.getByText("No session is scheduled.")).toBeVisible();
  });

  it("states the days since the last session when there is no gap to state", () => {
    // when
    render(<AliveQuestion snapshot={troubledSnapshotFixture()} />);

    // then
    expect(fact("since the last session")).toBe(
      "61 days since the last session",
    );
    expect(
      screen.queryByText(/typical gap between sessions/),
    ).not.toBeInTheDocument();
  });

  it("states the days since the last session ever held when nothing was held in the window", () => {
    // given
    const snapshot = withCadence({
      rhythm: "STALLED",
      sessionsHeld: 0,
      medianGapDays: null,
      lastHeldAt: "2026-06-01T12:00:00Z",
      status: { code: "STALLED", level: "WORRY" },
    });
    snapshot.heldSessionDates = [];

    // when
    render(<AliveQuestion snapshot={snapshot} />);

    // then
    expect(fact("since the last session")).toBe(
      "161 days since the last session",
    );
  });

  it("states no gap at all for a community that never held a session", () => {
    // given
    const snapshot = withCadence({
      rhythm: "DORMANT",
      sessionsHeld: 0,
      medianGapDays: null,
      nextSessionAt: null,
      lastHeldAt: null,
      status: { code: "DORMANT", level: "WORRY" },
    });
    snapshot.heldSessionDates = [];

    // when
    render(<AliveQuestion snapshot={snapshot} />);

    // then
    expect(
      screen.queryByText("since the last session"),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByText(/typical gap between sessions/),
    ).not.toBeInTheDocument();
    expect(fact("past sessions so far")).toBe("0 past sessions so far");
    expect(screen.getByText("No session is scheduled.")).toBeVisible();
  });

  it("draws each held session and the next one on a timeline", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(
      screen.getByRole("img", {
        name: "3 past sessions in the last 90 days, the next on 4 Dec",
      }),
    ).toBeVisible();
  });

  it("counts loves with their trend", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(fact("love given")).toBe("1 up from 0 love given");
  });

  it("pluralises loves given", () => {
    // given
    const snapshot = snapshotFixture({
      engagement: { loves: 4, trend: { previous: 4, direction: "FLAT" } },
    });

    // when
    render(<AliveQuestion snapshot={snapshot} />);

    // then
    expect(fact("loves given")).toBe("4 same as before loves given");
  });

  it("counts seats filled at held sessions beside the intent, with its trend", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(fact("attended")).toBe("18 up from 12 attended");
    const attended = screen.getByText("attended").closest("li");
    expect(attended?.nextElementSibling).toHaveTextContent(
      "said they would go",
    );
  });

  it("reads interest as its own figure, worded as intent", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(fact("said they would go")).toBe("6 up from 4 said they would go");
  });

  it("says how many held sessions have no recorded audience", () => {
    // given
    const healthy = snapshotFixture();
    const snapshot = snapshotFixture({
      people: { ...healthy.people, unrecordedSessions: 2 },
    });

    // when
    render(<AliveQuestion snapshot={snapshot} />);

    // then
    expect(
      screen.getByText("Audience not recorded for 2 held sessions"),
    ).toBeVisible();
  });

  it("adds no note when every held session has its audience", () => {
    // when
    render(<AliveQuestion snapshot={snapshotFixture()} />);

    // then
    expect(screen.queryByText(/audience not recorded/i)).toBeNull();
  });

  it("states its findings beside its evidence", () => {
    // given
    const snapshot = snapshotFixture({
      diagnosis: {
        findings: [
          { kind: "STRENGTH", code: "ON_RHYTHM" },
          { kind: "RISK", code: "SINGLE_POINT" },
        ],
      },
    });

    // when
    render(<AliveQuestion snapshot={snapshot} />);

    // then
    expect(screen.getByText("Sessions keep a steady rhythm.")).toBeVisible();
    expect(
      screen.queryByText("Every talk came from one person."),
    ).not.toBeInTheDocument();
  });
});

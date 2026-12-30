import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import type { HealthSnapshot } from "@/features/health/domain/health";
import { snapshotFixture } from "@/features/health/domain/snapshot-fixture";
import { RhythmArcs } from "@/features/health/ui/questions/RhythmArcs";

function snapshotOf(
  heldSessionDates: string[],
  cadence: Partial<HealthSnapshot["cadence"]> = {},
): HealthSnapshot {
  const snapshot = snapshotFixture({ heldSessionDates });
  return { ...snapshot, cadence: { ...snapshot.cadence, ...cadence } };
}

function arcs(container: HTMLElement, kind: "open" | "closed"): Element[] {
  return [...container.querySelectorAll(`[data-gap='${kind}']`)];
}

describe("RhythmArcs", () => {
  it("draws an arc per gap and says how long each lasted", () => {
    // when
    const { container } = render(
      <RhythmArcs
        snapshot={snapshotOf(
          [
            "2026-08-25T12:00:00Z",
            "2026-09-24T12:00:00Z",
            "2026-11-03T12:00:00Z",
          ],
          { lastHeldAt: "2026-11-03T12:00:00Z", nextSessionAt: null },
        )}
      />,
    );

    // then
    expect(arcs(container, "closed")).toHaveLength(2);
    expect(screen.getByText("30 days")).toBeVisible();
    expect(screen.getByText("40 days")).toBeVisible();
  });

  it("draws two sessions of one evening as one point that says so, each mark once", () => {
    // given
    const reported = vi.spyOn(console, "error").mockImplementation(() => {});
    const evening = "2026-10-16T09:00:00Z";

    // when
    const { container } = render(
      <RhythmArcs
        snapshot={snapshotOf([evening, evening, "2026-11-03T12:00:00Z"], {
          lastHeldAt: "2026-11-03T12:00:00Z",
        })}
      />,
    );

    // then
    const held = [...container.querySelectorAll("[data-session='held']")];
    expect(held.map((point) => point.textContent)).toEqual(["2", ""]);
    expect(arcs(container, "closed")).toHaveLength(1);
    expect(
      screen.getByRole("img", { name: /^3 past sessions/ }),
    ).toBeInTheDocument();
    expect(reported).not.toHaveBeenCalled();
    reported.mockRestore();
  });

  it("leaves the last gap open up to the next session", () => {
    // when
    const { container } = render(
      <RhythmArcs
        snapshot={snapshotOf(["2026-11-04T12:00:00Z"], {
          lastHeldAt: "2026-11-04T12:00:00Z",
          nextSessionAt: "2026-11-24T12:00:00Z",
        })}
      />,
    );

    // then
    expect(arcs(container, "open")).toHaveLength(1);
    expect(screen.getByText("20 days")).toBeVisible();
    expect(container.querySelector("[data-session='next']")).toHaveClass(
      "border-dashed",
    );
  });

  it("drops a date outside the window rather than drawing it off the edge", () => {
    // when
    const { container } = render(
      <RhythmArcs
        snapshot={snapshotOf(["2026-01-01T12:00:00Z", "2026-11-01T12:00:00Z"])}
      />,
    );

    // then
    expect(container.querySelectorAll("[data-session='held']")).toHaveLength(1);
  });

  it("names what it draws for a screen reader", () => {
    // when
    render(<RhythmArcs snapshot={snapshotFixture()} />);

    // then
    expect(
      screen.getByRole("img", {
        name: "3 past sessions in the last 90 days, the next on 4 Dec",
      }),
    ).toBeInTheDocument();
  });

  it("says so when no session was held", () => {
    // when
    render(<RhythmArcs snapshot={snapshotOf([], { lastHeldAt: null })} />);

    // then
    expect(screen.getByText("No past session in this window.")).toBeVisible();
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
  });
});

import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { HealthSnapshot } from "@/features/health/domain/health";
import { ReuseNarrowing } from "@/features/health/ui/questions/ReuseNarrowing";

function reuse(
  overrides: Partial<HealthSnapshot["reuse"]> = {},
): HealthSnapshot["reuse"] {
  return {
    opened: 214,
    artifactsOpened: 18,
    openingsTrend: { previous: 151, direction: "UP" },
    saves: 37,
    artifactsSaved: 12,
    helped: 9,
    notHelped: 4,
    savesTrend: { previous: 40, direction: "DOWN" },
    status: { code: "PAYING_OFF", level: "GREAT" },
    ...overrides,
  };
}

/** How wide the bundle stands at each of the three readings, as a share of its widest. */
function widths(container: HTMLElement): number[] {
  const [upper = "", lower = ""] = [
    ...container.querySelectorAll("[data-narrowing='edge']"),
  ].map((path) => path.getAttribute("d") ?? "");
  const levels = (path: string) =>
    [...path.matchAll(/L[\d.]+,([\d.]+)/g)]
      .slice(0, 3)
      .map(([, y]) => Number(y));
  const above = levels(upper);
  return levels(lower).map((y, index) =>
    Math.round(((y - (above[index] ?? 0)) / 152) * 100),
  );
}

describe("ReuseNarrowing", () => {
  it("reads across, widest first", () => {
    // when
    render(<ReuseNarrowing reuse={reuse()} />);

    // then
    const steps = screen.getAllByRole("listitem");
    expect(steps[0]).toHaveTextContent("214");
    expect(steps[1]).toHaveTextContent("37");
    expect(steps[2]).toHaveTextContent("9");
  });

  it("gives openings and saves their own trend", () => {
    // when
    render(<ReuseNarrowing reuse={reuse()} />);

    // then
    expect(screen.getByText("up from 151")).toBeVisible();
    expect(screen.getByText("down from 40")).toBeVisible();
  });

  it("gives confirmed helpful no trend, because it is the claim and not a flow", () => {
    // when
    render(<ReuseNarrowing reuse={reuse()} />);

    // then
    expect(screen.getAllByText(/^(up|down) from \d/)).toHaveLength(2);
  });

  it("never sums the three readings", () => {
    // when
    render(<ReuseNarrowing reuse={reuse()} />);

    // then
    expect(screen.queryByText("260")).not.toBeInTheDocument();
  });

  it("sizes each reading against the widest one", () => {
    // when
    const { container } = render(<ReuseNarrowing reuse={reuse()} />);

    // then - a reading too small to see keeps a visible least width
    expect(widths(container)).toEqual([100, 17, 5]);
  });

  it("stays inside its height when a later reading outruns the first", () => {
    // given - saves can outrun openings across a window boundary
    const { container } = render(
      <ReuseNarrowing reuse={reuse({ opened: 5, saves: 40, helped: 4 })} />,
    );

    // then
    expect(widths(container)).toEqual([13, 100, 10]);
  });

  it("draws no bundle when nothing was opened", () => {
    // when
    const { container } = render(
      <ReuseNarrowing reuse={reuse({ opened: 0, saves: 0, helped: 0 })} />,
    );

    // then
    expect(container.querySelector("[data-narrowing]")).toBeNull();
    expect(screen.getAllByText("0")).toHaveLength(3);
  });
});

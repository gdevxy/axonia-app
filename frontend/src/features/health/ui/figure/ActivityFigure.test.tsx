import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";

import { snapshotFixture } from "@/features/health/domain/snapshot-fixture";
import { ActivityFigure } from "@/features/health/ui/figure/ActivityFigure";

const SERIES = {
  talks: [0, 5, 0, 4, 0, 0, 4, 0, 0, 0, 4, 0],
  people: [2, 8, 3, 7, 1, 2, 7, 3, 2, 4, 6, 5],
  joins: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1],
  attended: [0, 6, 0, 5, 0, 0, 9, 0, 0, 0, 1, 0],
};

function renderFigure(series = SERIES) {
  return render(<ActivityFigure snapshot={snapshotFixture({ series })} />);
}

function buckets() {
  return screen.getAllByRole("button", { name: /talks?,/ });
}

function tip(): (string | null)[] {
  return [...document.querySelectorAll("[data-tip] li")].map((row) =>
    [...row.querySelectorAll("span")]
      .map((part) => part.textContent)
      .filter(Boolean)
      .join(" "),
  );
}

describe("ActivityFigure", () => {
  it("renders twelve focusable buckets", () => {
    // when
    renderFigure();

    // then
    expect(buckets()).toHaveLength(12);
  });

  it("shows a bucket's date range and its four counts on focus", async () => {
    // given
    renderFigure();

    // when
    await userEvent.tab();
    await userEvent.tab();
    await userEvent.tab();
    await userEvent.tab();

    // then
    expect(screen.getByText("2 Sep to 10 Sep")).toBeVisible();
    expect(tip()).toEqual([
      "4 talks",
      "7 people involved",
      "5 attended",
      "0 new members",
    ]);
  });

  it("lists the counts as talks, people involved, attended, then new members", () => {
    // given
    renderFigure();

    // when
    fireEvent.mouseEnter(buckets()[3]!);

    // then
    expect(tip()).toEqual([
      "4 talks",
      "7 people involved",
      "5 attended",
      "0 new members",
    ]);
  });

  it("says one new member and one person involved in the singular", () => {
    // given
    renderFigure({ ...SERIES, people: SERIES.people.map(() => 1) });

    // when
    fireEvent.mouseEnter(buckets()[10]!);

    // then
    expect(tip()).toContain("1 person involved");
    expect(tip()).toContain("1 new member");
  });

  it("shows a bucket's counts on hover too", () => {
    // given
    renderFigure();

    // when
    fireEvent.mouseEnter(buckets()[10]!);

    // then
    expect(tip()).toContain("1 new member");
    expect(tip()).toContain("6 people involved");
    expect(tip()).toContain("1 attended");
  });

  it("hides the counts again when the pointer leaves", () => {
    // given
    renderFigure();
    fireEvent.mouseEnter(buckets()[10]!);

    // when
    fireEvent.mouseLeave(buckets()[10]!);

    // then
    expect(tip()).toEqual([]);
  });

  it("names each bucket with its range and counts for a screen reader", () => {
    // when
    renderFigure();

    // then
    expect(buckets()[3]).toHaveAccessibleName(
      "2 Sep to 10 Sep: 4 talks, 7 people involved, 5 attended, 0 new members",
    );
  });

  it("summarises the window in one line", () => {
    // when
    renderFigure();

    // then
    expect(
      screen.getByRole("group", {
        name: "Last 90 days: 3 past sessions, the next on 4 Dec, 17 talks, 21 attended, 2 new members, at most 8 people involved in one stretch",
      }),
    ).toBeInTheDocument();
  });

  it("labels the axis with dates up to today", () => {
    // when
    renderFigure();

    // then
    expect(screen.getByText("11 Aug")).toBeInTheDocument();
    expect(screen.getByText("Today")).toBeInTheDocument();
  });

  it("colours its marks with data tones only, never a status colour", () => {
    // when
    const { container } = renderFigure();

    // then
    const classes = [...container.querySelectorAll("*")]
      .map((mark) => mark.getAttribute("class") ?? "")
      .join(" ");
    expect(classes).toMatch(/data-1/);
    expect(classes).not.toMatch(/success|warning|danger/);
  });

  it("draws one piece per talk and gives new members a scale of their own", () => {
    // when
    const { container } = renderFigure();

    // then
    const bars = (name: string) => [
      ...container.querySelectorAll<HTMLElement>(`[data-mark="${name}"]`),
    ];
    expect(bars("talks").map((bar) => bar.childElementCount)).toEqual([
      5, 4, 4, 4,
    ]);
    expect(bars("talks")[0]?.style.height).toBe("100%");
    expect(bars("joins").map((bar) => bar.style.height)).toEqual([
      "20%",
      "20%",
    ]);
  });

  it("sets the held sessions at their dates and the next one ahead of today", () => {
    // when
    const { container } = renderFigure();

    // then
    const places = (kind: string) =>
      [
        ...container.querySelectorAll<HTMLElement>(`[data-session="${kind}"]`),
      ].map((mark) => Number.parseFloat(mark.style.left));
    const held = places("held");
    expect(held).toHaveLength(3);
    expect(held).toEqual([...held].sort((a, b) => a - b));
    expect(places("next")[0]).toBeGreaterThan(held[2] ?? 100);
  });

  it("counts the sessions of one evening on a single point", () => {
    // given
    const evening = "2026-10-16T09:00:00Z";

    // when
    const { container } = render(
      <ActivityFigure
        snapshot={snapshotFixture({
          heldSessionDates: [evening, evening, "2026-11-03T12:00:00Z"],
        })}
      />,
    );

    // then
    const held = [...container.querySelectorAll('[data-session="held"]')];
    expect(held.map((point) => point.textContent)).toEqual(["2", ""]);
  });

  it("sets the tip beside its bucket, clear of the bucket's own marks", () => {
    // given
    renderFigure();

    // when
    fireEvent.mouseEnter(buckets()[1]!);

    // then
    const tip = document.querySelector<HTMLElement>("[data-tip]");
    expect(tip?.style.left).toBe(`${(2 / 12) * 100}%`);
  });
});

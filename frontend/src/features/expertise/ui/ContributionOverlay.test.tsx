import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import {
  draw,
  inOwnCell,
  mark,
} from "@/features/expertise/ui/contribution-overlay-fixture";
import { MAX_OVERLAY_BUTTONS } from "@/features/expertise/ui/ContributionOverlay";

describe("ContributionOverlay", () => {
  it("gives every mark a real button a keyboard can reach", () => {
    draw([mark(1)]);

    expect(
      screen.getByRole("button", {
        name: /Scaling Kafka, a talk by Ada Lovelace/,
      }),
    ).toBeInTheDocument();
  });

  it("selects the contribution it names", async () => {
    const onSelect = vi.fn();
    draw([mark(1)], { onSelect });

    await userEvent.click(screen.getByRole("button"));

    expect(onSelect).toHaveBeenCalledWith(1);
  });

  it("marks the selected one as current", () => {
    draw([mark(1)], { selectedId: 1 });

    expect(screen.getByRole("button")).toHaveAttribute("aria-current", "true");
  });

  /** The cue itself is the mark: the drawing paints the chosen one in the map's chosen ink, which is a cue a
   *  crowded area cannot lose. See `mark-sprites.ts` and the two canvases. */
  it("leaves the chosen mark looking like every other target", () => {
    draw([mark(1), mark(2, 300, 200)], { selectedId: 1 });
    const [chosen, other] = screen.getAllByRole("button");

    expect(chosen!.className).toBe(other!.className);
  });

  it("names a mark by its area when no label was resolved", () => {
    draw([mark(9)], { labels: new Map() });

    expect(screen.getByRole("button", { name: /kafka/ })).toBeInTheDocument();
  });

  it("places a button wherever the spot function puts it, whatever drew the mark", () => {
    draw([mark(1)], {
      spotOf: () => ({ left: 0.25, top: 0.75 }),
      labels: new Map(),
    });

    const actual = screen.getByRole("button");

    expect(actual.style.left).toBe("25%");
    expect(actual.style.top).toBe("75%");
  });

  it("draws no button for a mark the reading has nowhere to put", () => {
    draw([mark(1)], { spotOf: () => null, labels: new Map() });

    expect(screen.queryByRole("button")).toBeNull();
  });

  it("caps how many targets it draws", () => {
    const many = Array.from({ length: MAX_OVERLAY_BUTTONS + 20 }, (_, index) =>
      mark(index + 1),
    );

    draw(many, { labels: new Map(), spotOf: inOwnCell(many) });

    expect(screen.getAllByRole("button")).toHaveLength(MAX_OVERLAY_BUTTONS);
  });

  it("draws no target a neighbouring target would cover", () => {
    // Every one of these sits inside one 24px circle. Drawn, they would be one button with four hundred
    // invisible siblings on top of it, and a pointer aimed at any of them would get whichever was last.
    const heap = Array.from({ length: 400 }, (_, index) =>
      mark(index + 1, 300 + (index % 5), 200 + (index % 3)),
    );

    draw(heap, { labels: new Map() });

    expect(screen.getAllByRole("button")).toHaveLength(1);
  });
});

/**
 * The budget used to be spent by reach descending, and only a slot has a reach: on a community with hundreds of
 * talks an artifact was never reachable at all, and the tab order was a ranking of people by audience size.
 */
describe("what the budget keeps", () => {
  const busy = [
    ...Array.from({ length: 500 }, (_, index) => mark(index + 1)),
    mark(9001, 0, 0, "ARTIFACT"),
    mark(9002, 0, 0, "ARTIFACT"),
    mark(9003, 0, 0, "ARTIFACT"),
  ];

  const busyLabels = new Map(busy.map((m) => [m.signalId, `s${m.signalId}`]));
  const busySpots = inOwnCell(busy);

  it("keeps every artifact reachable under a flood of talks", () => {
    draw(busy, { labels: busyLabels, spotOf: busySpots });

    for (const id of [9001, 9002, 9003]) {
      expect(
        screen.getByRole("button", { name: `s${id}` }),
      ).toBeInTheDocument();
    }
  });

  it("spends the budget across all four kinds rather than on one", () => {
    draw(busy, { labels: busyLabels, spotOf: busySpots });

    expect(screen.getAllByRole("button")).toHaveLength(MAX_OVERLAY_BUTTONS);
  });

  it("orders the tab stops by id", () => {
    const marks = [mark(3, 300, 100), mark(1, 100, 100), mark(2, 200, 100)];

    draw(marks, {
      labels: new Map(marks.map((m) => [m.signalId, `s${m.signalId}`])),
    });

    expect(
      screen.getAllByRole("button").map((button) => button.textContent),
    ).toEqual(["s1", "s2", "s3"]);
  });
});

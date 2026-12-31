import { render } from "@testing-library/react";

import type { PlacedContribution } from "@/features/expertise/ui/contribution-placement";
import { ContributionOverlay } from "@/features/expertise/ui/ContributionOverlay";
import type { Spot } from "@/features/expertise/ui/stream-layout";

const size = { width: 800, height: 500 };

export function mark(
  signalId: number,
  x = 100,
  y = 100,
  sourceType: PlacedContribution["sourceType"] = "SLOT",
): PlacedContribution {
  return {
    signalId,
    tag: "kafka",
    x,
    y,
    slot: 0,
    sourceType,
    userId: "u1",
    occurredAt: 0,
  };
}

/** The camera at rest: a mark is seen where it lies in the box. */
const straight = ({ x, y }: PlacedContribution): Spot => ({
  left: x / size.width,
  top: y / size.height,
});

/**
 * Places each mark in its own cell of a coarse grid across the whole box, so no two targets can disturb each
 * other. Handed in as the spot function, it takes the camera out of the question and leaves the budget as the
 * only thing deciding how many buttons there are.
 */
export function inOwnCell(marks: PlacedContribution[]) {
  // A 30px pitch in both axes, comfortably over the 24px diameter, on a 800x500 box: 26 by 16 cells, which is
  // more than the budget so the budget is what runs out first.
  const pitch = 30;
  const columns = 26;
  const at = new Map(
    marks.map((m, index) => [
      m.signalId,
      {
        left: ((0.5 + (index % columns)) * pitch) / size.width,
        top: ((0.5 + Math.floor(index / columns)) * pitch) / size.height,
      },
    ]),
  );
  return (m: PlacedContribution) => at.get(m.signalId) ?? null;
}

const labels = new Map([[1, "Scaling Kafka, a talk by Ada Lovelace"]]);

export function draw(
  marks: PlacedContribution[],
  overrides: Partial<{
    spotOf: (mark: PlacedContribution) => Spot | null;
    labels: ReadonlyMap<number, string>;
    selectedId: number | null;
    onSelect: (signalId: number) => void;
  }> = {},
) {
  return render(
    <ContributionOverlay
      spotOf={overrides.spotOf ?? straight}
      size={size}
      marks={marks}
      labels={overrides.labels ?? labels}
      selectedId={overrides.selectedId ?? null}
      onSelect={overrides.onSelect ?? (() => {})}
    />,
  );
}

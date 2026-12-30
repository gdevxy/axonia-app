import { seededRandom } from "@/lib/seeded-random";

/** The box a section's fibres are drawn in, stretched to the height of its row. */
export const FIBRE_BOX = { width: 56, height: 100 } as const;

const FIBRES = 9;
const STEPS = 28;
const REACH = 17;

/** The fibres between two sections: they leave one node together, part, and meet at the next. */
export function programmeFibres(sectionId: number): readonly string[] {
  const random = seededRandom(sectionId);
  const middle = FIBRE_BOX.width / 2;
  return Array.from({ length: FIBRES }, () => {
    const reach = REACH * (0.25 + random() * 0.75);
    const turns = 1 + random() * 1.6;
    const lag = random() * Math.PI * 2;
    const points = Array.from({ length: STEPS + 1 }, (_, step) => {
      const at = step / STEPS;
      const parted = Math.sin(at * Math.PI) ** 0.8;
      const x = middle + reach * parted * Math.sin(at * turns * Math.PI + lag);
      return `${x.toFixed(1)} ${(at * FIBRE_BOX.height).toFixed(1)}`;
    });
    return `M${points.join("L")}`;
  });
}

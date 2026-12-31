import { beforeEach, describe, expect, it } from "vitest";

import { lensOf } from "@/features/expertise/ui/map/ball-camera";
import type { Place } from "@/features/expertise/ui/map/ball-layout";
import { KnotStage } from "@/features/expertise/ui/map/knot-stage";

const BOX = { width: 800, height: 600, covered: 0, zoom: 1 };
const LENS = lensOf(
  { yaw: 0, pitch: 0, round: 1, zoom: 1, panX: 0, panY: 0 },
  BOX,
);
const FRONT: Place = { ball: [0, 0, 1], flat: [0, 0] };
const BACK: Place = { ball: [0, 0, -1], flat: [0, 0] };
const RIGHT: Place = { ball: [1, 0, 0], flat: [0, 0] };

const list = document.createElement("ul");
const glow = document.createElement("span");
const knots = () => [...list.querySelectorAll<HTMLElement>("[data-knot]")];
const names = () => [...list.querySelectorAll<HTMLElement>("[data-knot-name]")];

function widen(element: HTMLElement, width: number) {
  Object.defineProperty(element, "offsetWidth", { value: width });
}

describe("KnotStage", () => {
  beforeEach(() => {
    list.innerHTML = `
      <li><button data-knot="tag"><span data-knot-name>kafka</span></button></li>
      <li><button data-knot="tag"></button></li>
      <li><button data-knot="tag"><span data-knot-name>flink</span></button></li>`;
  });

  it("puts each knot where its threads meet, the near ones larger and more solid", () => {
    // given
    const stage = new KnotStage(list, glow);
    stage.gather();

    // when
    stage.place([FRONT, BACK, RIGHT], LENS, BOX);

    // then
    const [front, back] = knots();
    expect(front!.style.transform).toContain("translate(400px, 300px)");
    expect(front!.style.opacity).toBe("1");
    expect(Number(back!.style.opacity)).toBeLessThan(0.3);
    expect(Number(front!.style.zIndex)).toBeGreaterThan(
      Number(back!.style.zIndex),
    );
    expect(glow.style.opacity).toBe("1");
  });

  it("sets back what is not lit", () => {
    // given
    const stage = new KnotStage(list, glow);
    stage.gather();
    stage.light(new Set([1]));

    // when
    stage.place([FRONT, FRONT, RIGHT], LENS, BOX);

    // then
    const [other, lit] = knots();
    expect(Number(other!.style.opacity)).toBeLessThan(
      Number(lit!.style.opacity),
    );
    expect(Number(lit!.style.zIndex)).toBeGreaterThan(
      Number(other!.style.zIndex),
    );
  });

  it("stands a name on the left where the right has no room for it", () => {
    // given
    names().forEach((name) => widen(name, 240));
    const stage = new KnotStage(list, glow);
    stage.gather();

    // when
    stage.place([FRONT, BACK, RIGHT], LENS, BOX);

    // then
    expect(names().map(({ dataset }) => dataset.side)).toStrictEqual([
      "right",
      "left",
    ]);
    expect(names()[0]!.dataset.shown).toBe("true");
  });
});

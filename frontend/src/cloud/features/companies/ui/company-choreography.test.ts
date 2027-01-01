import { describe, expect, it, vi } from "vitest";

import { applyCues } from "@/components/patterns/ceremony/cues";

import {
  COMPANY_LENGTH,
  companyCues,
  companyPainter,
} from "./company-choreography";
import { neighboursAt } from "./company-neighbours";
import { wallPoints } from "./company-walls";

const box = new DOMRect(400, 300, 480, 200);
const community = new DOMRect(560, 400, 160, 60);
const home = { card: box, community };
const field = { width: 1280, height: 800 };

const inside = ({ x, y }: { x: number; y: number }) =>
  x > box.left && x < box.right && y > box.top && y < box.bottom;
const offScreen = ({ x, y }: { x: number; y: number }) =>
  x < 0 || x > field.width || y < 0 || y > field.height;

function card() {
  const root = document.createElement("div");
  root.innerHTML = `
    <div data-ceremony-part="walls"></div>
    <p data-ceremony-part="company">Northwind</p>
    <p data-ceremony-part="community">Platform Guild</p>`;
  Object.defineProperty(root, "offsetWidth", { value: 480 });
  root.getBoundingClientRect = () => box;
  return root;
}

const opacityOf = (root: HTMLElement, part: string) =>
  root.querySelector<HTMLElement>(`[data-ceremony-part="${part}"]`)?.style
    .opacity;

describe("the public communities", () => {
  it("stand around the community first, tied to it", () => {
    // when
    const actual = neighboursAt(0.8, home, field);

    // then
    expect(actual.length).toBeGreaterThan(6);
    expect(actual.some(({ knot }) => inside(knot) || offScreen(knot))).toBe(
      false,
    );
    expect(
      actual.every(
        ({ tie }) =>
          tie.x >= community.left - 1e-6 &&
          tie.x <= community.right + 1e-6 &&
          tie.y >= community.top - 1e-6 &&
          tie.y <= community.bottom + 1e-6,
      ),
    ).toBe(true);
  });

  it("have all drifted away before the walls are closed", () => {
    // when
    const actual = neighboursAt(3.2, home, field);

    // then
    expect(actual).toEqual([]);
  });
});

describe("the walls", () => {
  it("start below the community and meet above it", () => {
    // when
    const [right, left] = wallPoints(box, 20);

    // then
    expect(right?.[0]).toMatchObject({ x: 640, y: 500 });
    expect(left?.[0]).toMatchObject({ x: 640, y: 500 });
    expect(right?.at(-1)?.x).toBeCloseTo(640);
    expect(right?.at(-1)?.y).toBeCloseTo(300);
    expect(left?.at(-1)?.x).toBeCloseTo(640);
  });
});

describe("companyCues", () => {
  it("raises the company name after the walls", () => {
    // given
    const root = card();

    // when
    applyCues(root, companyCues(), 2.4);

    // then
    expect(opacityOf(root, "community")).toBe("1");
    expect(opacityOf(root, "company")).toBe("0");
  });

  it("ends with everything in place", () => {
    // given
    const root = card();

    // when
    applyCues(root, companyCues(), COMPANY_LENGTH);

    // then
    for (const part of ["walls", "company", "community"]) {
      expect(opacityOf(root, part)).toBe("1");
    }
  });
});

describe("companyPainter", () => {
  function context() {
    const gradient = { addColorStop: vi.fn() };
    const calls = { stroke: vi.fn(), fill: vi.fn() };
    const canvas = {
      ...calls,
      save: vi.fn(),
      restore: vi.fn(),
      beginPath: vi.fn(),
      moveTo: vi.fn(),
      lineTo: vi.fn(),
      quadraticCurveTo: vi.fn(),
      arc: vi.fn(),
      createRadialGradient: () => gradient,
    };
    return { ...calls, canvas: canvas as unknown as CanvasRenderingContext2D };
  }

  it.each([
    ["the threads to the others", 0.8],
    ["the walls", 2.8],
  ])("draws %s", (_, t) => {
    // given
    const { canvas, stroke } = context();

    // when
    companyPainter(canvas, t, card());

    // then
    expect(stroke).toHaveBeenCalled();
  });

  it("leaves nothing behind once the card has settled", () => {
    // given
    const { canvas, stroke, fill } = context();

    // when
    companyPainter(canvas, COMPANY_LENGTH + 0.8, card());

    // then
    expect(stroke).not.toHaveBeenCalled();
    expect(fill).not.toHaveBeenCalled();
  });
});

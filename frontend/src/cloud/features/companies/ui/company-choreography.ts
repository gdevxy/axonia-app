import {
  type Cue,
  fadeIn,
  part,
  rise,
  sheen,
} from "@/components/patterns/ceremony/cues";
import {
  type Painter,
  viewportField,
} from "@/components/patterns/ceremony/paint";
import {
  type Beat,
  easeInOutCubic,
  progress,
} from "@/components/patterns/ceremony/timeline";

import {
  drawNeighbour,
  NEIGHBOUR_BEATS,
  neighboursAt,
} from "./company-neighbours";
import { drawWall, wallPoints } from "./company-walls";

export const COMPANY_LENGTH = 4.3;

const BEATS = {
  weave: { start: 1.7, duration: 1.3 },
  walls: { start: 2.8, duration: 0.6 },
  company: { start: 2.9, duration: 0.7 },
  sheen: { start: 3.4, duration: 0.8 },
  weaveFade: { start: COMPANY_LENGTH - 0.5, duration: 0.9 },
} satisfies Record<string, Beat>;

export function companyCues(): Cue[] {
  return [
    {
      selector: part("community"),
      beat: NEIGHBOUR_BEATS.arrive,
      style: fadeIn,
    },
    { selector: part("walls"), beat: BEATS.walls, style: fadeIn },
    { selector: part("company"), beat: BEATS.company, style: rise(44) },
    { selector: part("company"), beat: BEATS.sheen, style: sheen },
  ];
}

/** The corner of the card, which the stage may have enlarged. */
const CORNER = 20;
/** Between the community and the threads that hold it. */
const AIR = 18;

function communityOn(card: HTMLElement): DOMRect {
  const { left, top, width, height } = (
    card.querySelector(part("community")) ?? card
  ).getBoundingClientRect();
  return new DOMRect(left - AIR, top - AIR, width + 2 * AIR, height + 2 * AIR);
}

export const companyPainter: Painter = (context, t, card) => {
  const box = card.getBoundingClientRect();
  const home = { card: box, community: communityOn(card) };
  context.save();
  context.globalCompositeOperation = "lighter";
  for (const neighbour of neighboursAt(t, home, viewportField())) {
    drawNeighbour(context, neighbour, t);
  }
  const built = easeInOutCubic(progress(BEATS.weave, t));
  const alpha = 1 - progress(BEATS.weaveFade, t);
  if (built > 0 && alpha > 0) {
    const scale = box.width / (card.offsetWidth || box.width);
    const [right, left] = wallPoints(box, CORNER * scale);
    drawWall(context, right, { built, alpha, side: 1 });
    drawWall(context, left, { built, alpha, side: -1 });
  }
  context.restore();
};

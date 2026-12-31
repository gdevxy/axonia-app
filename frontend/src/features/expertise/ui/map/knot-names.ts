import type { Spot } from "@/features/expertise/ui/map/ball-camera";

export interface NamedSpot {
  readonly spot: Spot;
  /** Half the knot's own width, which its name starts after. */
  readonly reach: number;
  readonly width: number;
  readonly height: number;
  readonly leads: boolean;
  /** How far forward its knot is painted; a higher one is painted over a lower. */
  readonly over: number;
  /** Told apart from the rest right now, so its name shows from behind too. */
  readonly lit: boolean;
  /** Its name stands left of it, for want of room on the right. */
  readonly flips: boolean;
}

export const NAME_GAP = 6;
const AIR = 3;
const SEEN_FROM = { subject: -0.25, tag: 0.12 } as const;

interface Taken {
  readonly left: number;
  readonly right: number;
  readonly top: number;
  readonly bottom: number;
}

const touches = (a: Taken, b: Taken) =>
  a.left < b.right + AIR &&
  a.right + AIR > b.left &&
  a.top < b.bottom &&
  a.bottom > b.top;

const knotOf = ({ spot, reach }: NamedSpot): Taken => ({
  left: spot.x - reach,
  right: spot.x + reach,
  top: spot.y - reach,
  bottom: spot.y + reach,
});

/** Which names have room, clear of each other and of the knots before them: those told apart first, then subjects, then whatever is nearest. */
export function namesWithRoom(names: readonly NamedSpot[]): boolean[] {
  const shown = names.map(() => false);
  const taken: Taken[] = [];
  const knots = names.map(knotOf);
  const order = names
    .map((name, place) => ({ name, place }))
    .filter(
      ({ name }) =>
        name.lit ||
        name.spot.depth > (name.leads ? SEEN_FROM.subject : SEEN_FROM.tag),
    )
    .sort(
      (a, b) =>
        Number(b.name.lit) - Number(a.name.lit) ||
        Number(b.name.leads) - Number(a.name.leads) ||
        b.name.spot.depth - a.name.spot.depth,
    );
  for (const { name, place } of order) {
    const { spot, reach, width, height, flips } = name;
    const left = flips
      ? spot.x - reach - NAME_GAP - width
      : spot.x + reach + NAME_GAP;
    const box = {
      left,
      right: left + width,
      top: spot.y - height / 2,
      bottom: spot.y + height / 2,
    };
    const hidden = names.some(
      (other, at) =>
        at !== place && other.over >= name.over && touches(box, knots[at]!),
    );
    if (hidden || taken.some((other) => touches(box, other))) continue;
    taken.push(box);
    shown[place] = true;
  }
  return shown;
}

import {
  type Box,
  type Lens,
  type Spot,
  spotOf,
} from "@/features/expertise/ui/map/ball-camera";
import type { Place } from "@/features/expertise/ui/map/ball-layout";
import {
  NAME_GAP,
  namesWithRoom,
} from "@/features/expertise/ui/map/knot-names";
import { knotTowards } from "@/features/expertise/ui/map/knot-towards";

const FARTHEST = 0.62;
const FAINTEST = 0.2;
const SET_BACK = 0.3;
const GLOW_REACH = 1.34;
/** Past this many, knots shrink to leave each other room, though never so far that a name is hard to read. */
const ROOMY_COUNT = 60;
const SMALLEST = 0.8;
/** From here forward a knot is solid, so no thread shows through it. */
const SOLID_FROM = 0.3;

interface Held {
  readonly element: HTMLElement;
  readonly name: HTMLElement | null;
  readonly reach: number;
  readonly width: number;
  readonly height: number;
  readonly leads: boolean;
}

function solidity(depth: number): number {
  const share = Math.min(1, (depth + 1) / (SOLID_FROM + 1));
  return FAINTEST + (1 - FAINTEST) * share * share;
}

/** How far forward a knot is painted: the nearer the further, subjects before tags, and what is lit before all. */
const layerOf = (near: number, leads: boolean, lit: boolean) =>
  Math.round(near * 100) + (leads ? 30 : 0) + (lit ? 100 : 0);

/** Keeps the knots on the page where the threads meet, on every frame. */
export class KnotStage {
  private held: readonly Held[] = [];
  private spots: readonly Spot[] = [];
  private lit: ReadonlySet<number> | null = null;

  constructor(
    private readonly list: HTMLElement,
    private readonly glow: HTMLElement,
  ) {}

  /** Takes the knots as the page holds them now, and measures each name once. */
  gather(): void {
    this.held = [...this.list.querySelectorAll<HTMLElement>("[data-knot]")].map(
      (element) => {
        const name = element.querySelector<HTMLElement>("[data-knot-name]");
        return {
          element,
          name,
          reach: element.offsetWidth / 2,
          width: name?.offsetWidth ?? 0,
          height: name?.offsetHeight ?? 0,
          leads: element.dataset.knot === "subject",
        };
      },
    );
    this.spots = this.held.map(() => ({ x: 0, y: 0, depth: 1 }));
  }

  /** Hands the keyboard on to the knot a key leads to, and tells whether the key leads anywhere. */
  focusFrom(place: number, key: string): boolean {
    const next = knotTowards(key, place, this.spots);
    if (next === null) return false;
    this.held[next]?.element.focus({ preventScroll: true });
    return true;
  }

  light(lit: ReadonlySet<number> | null): void {
    this.lit = lit;
  }

  place(
    places: readonly Place[],
    lens: Lens,
    { width, height, covered, zoom }: Box & { readonly zoom: number },
  ): void {
    const reach = lens.radius * GLOW_REACH;
    this.glow.style.transform = `translate(${lens.centreX - reach}px, ${lens.centreY - reach}px) scale(${reach / 100})`;
    this.glow.style.opacity = String(lens.round);
    const crowded = (ROOMY_COUNT / Math.max(1, this.held.length)) ** 0.35;
    const growth = zoom ** 0.4 * Math.max(SMALLEST, Math.min(1, crowded));
    const named = this.held.map((held, place) => {
      const spot = spotOf(places[place]!, lens);
      const near = (spot.depth + 1) / 2;
      const scale = (FARTHEST + (1.12 - FARTHEST) * near) * growth;
      const lit = this.lit?.has(place) ?? false;
      const strength = this.lit !== null && !lit ? SET_BACK : 1;
      const { style } = held.element;
      style.transform = `translate(${spot.x}px, ${spot.y}px) translate(-50%, -50%) scale(${scale})`;
      style.opacity = String(solidity(spot.depth) * strength);
      const over = layerOf(near, held.leads, lit);
      style.zIndex = String(over);
      const outside =
        spot.x < 0 || spot.x > width - covered || spot.y < 0 || spot.y > height;
      const flips =
        spot.x + (held.reach + held.width) * scale + NAME_GAP > width - covered;
      return {
        spot,
        reach: held.reach * scale,
        width: held.width * scale,
        height: held.height * scale,
        leads: held.leads,
        over,
        lit: lit && !outside,
        flips,
      };
    });
    this.spots = named.map(({ spot }) => spot);
    const shown = namesWithRoom(named);
    this.held.forEach(({ name }, place) => {
      if (name === null) return;
      name.dataset.shown = String(shown[place]);
      name.dataset.side = named[place]!.flips ? "left" : "right";
    });
  }
}

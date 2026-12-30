import type { Projection } from "@/components/nerve/camera";
import type { Weave } from "@/components/nerve/nerve-data";
import type {
  NerveRenderer,
  NerveRun,
  NerveScene,
} from "@/components/nerve/nerve-renderer";
import { hasFastWebGl2 } from "@/lib/webgl-support";

type FrameListener = (projection: Projection, weave: Weave) => void;

/** How far a page scrolls before the picture behind it is gone, in pixels. */
const FADED_AFTER = 280;

/** What the pages say to the one canvas behind them. It outlives them, so a change of page is a move. */
export class NerveStore {
  private base: NerveScene | null = null;
  private page: NerveScene | null = null;
  private asleep = false;
  private given = true;
  private readonly dimmers = new Set<(light: number) => void>();
  private readonly lifters = new Set<(lift: number) => void>();
  private top = 0;
  private light = 1;
  private anchored = false;
  private readonly changes = new Set<() => void>();
  private renderer: NerveRenderer | null = null;
  private readonly listeners = new Set<FrameListener>();
  private latest: Parameters<FrameListener> | null = null;

  attach(renderer: NerveRenderer | null): void {
    this.renderer = renderer;
  }

  /** What is on show: the page's own picture, else that of the place it stands in, else none. */
  readonly scene = (): NerveScene | null =>
    this.asleep ? null : (this.page ?? this.base);

  /** Whether a picture can be drawn at all. Known from the first render on. */
  readonly drawable = (): boolean => this.given && hasFastWebGl2();

  /** Tells the pages that the picture is gone for good, or back. */
  draws(given: boolean): void {
    this.given = given;
    this.changed();
  }

  readonly subscribe = (listener: () => void): (() => void) => {
    this.changes.add(listener);
    return () => this.changes.delete(listener);
  };

  showPlace(scene: NerveScene | null): void {
    this.base = scene;
    this.changed();
  }

  showPage(scene: NerveScene | null): void {
    this.page = scene;
    this.changed();
  }

  /** Stops the picture for a page that draws another one: only one runs at a time. */
  rest(asleep: boolean): void {
    this.asleep = asleep;
    this.changed();
  }

  /** Tells the light there is now, then every change of it. */
  onDim(listener: (light: number) => void): () => void {
    this.dimmers.add(listener);
    listener(this.light);
    return () => this.dimmers.delete(listener);
  }

  onLift(listener: (lift: number) => void): () => void {
    this.lifters.add(listener);
    return () => this.lifters.delete(listener);
  }

  /** Makes the picture part of the page: it moves up with it instead of fading behind it. */
  anchor(anchored: boolean): void {
    this.anchored = anchored;
    this.scrolled(this.top);
  }

  /** Fades the picture or moves it up as the page scrolls, so text never lies on moving light. */
  scrolled(top: number): void {
    this.top = top;
    this.light = this.anchored ? 1 : Math.max(0, 1 - top / FADED_AFTER);
    for (const dim of this.dimmers) dim(this.light);
    for (const lift of this.lifters) lift(this.anchored ? top : 0);
  }

  private changed(): void {
    const scene = this.scene();
    if (scene !== null) this.renderer?.show(scene);
    for (const listener of this.changes) listener();
  }

  flash(column: number, strand: number | null): void {
    this.renderer?.flash(column, strand);
  }

  /** Runs a light to a column; without a picture it has arrived at once. */
  travel(run: NerveRun): void {
    if (this.renderer === null || this.scene() === null) run.onArrival();
    else this.renderer.travel(run);
  }

  /** Tells the last frame at once, since a picture that stands still draws no further one. */
  onFrame(listener: FrameListener): () => void {
    this.listeners.add(listener);
    if (this.latest !== null) listener(...this.latest);
    return () => this.listeners.delete(listener);
  }

  readonly emitFrame: FrameListener = (projection, weave) => {
    this.latest = [projection, weave];
    for (const listener of this.listeners) listener(projection, weave);
  };
}
